package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.mixin.GraftingAbilityAccessor;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import de.jakob.lotm.attachments.FoolingComponent;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.util.helper.AbilityUtil;
import dev.architectury.event.EventResult;
import io.github.manasmods.manascore.network.api.util.Changeable;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.manascore.skill.api.SkillEvents;
import io.github.manasmods.manascore.skill.impl.SkillStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import oshi.util.tuples.Pair;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Fool pathway effects on Tensura skill casts (every Tensura skill press goes through ManasCore's activation event):
 *  - Fooling: a fooled being's skills misfire like LOTM abilities do: 25% fizzle, otherwise a random other
 *    skill of theirs goes off instead. This covers LOTM abilities cast from Tensura's slots too.
 *  - Grafting > Abilities: a grafted being's Tensura skills come out of the other end of the graft.
 *    (Its LOTM abilities are already redirected by LOTM itself.)
 */
public final class SkillCastLink {
    private static final int FOOL_COLOR = 0xa26fc9;

    public static void register() {
        SkillEvents.ACTIVATE_SKILL.register(SkillCastLink::onActivate);
    }

    private static EventResult onActivate(Changeable<ManasSkillInstance> changeable, LivingEntity owner, int keyNumber, int mode) {
        if (owner == null || !(owner.level() instanceof ServerLevel)) return EventResult.pass();
        ManasSkillInstance instance = changeable.get();
        if (instance == null) return EventResult.pass();
        if (com.mcslop.tensuralotm.artifact.AntigonusPuppetItem.stage(owner) >= 1) return EventResult.interruptFalse();        // in the puppet's threads

        if (BridgeConfig.FOOLING_AFFECTS_TENSURA_SKILLS.get() && isFooled(owner)) {
            if (ThreadLocalRandom.current().nextFloat() < 0.25f) {
                AbilityUtil.sendActionBar(owner, Component.translatable("tensuralotm.fooled.fizzle").withColor(FOOL_COLOR));
                return EventResult.interruptFalse();
            }
            ManasSkillInstance other = randomOtherSkill(owner, instance, mode);
            if (other == null) {
                AbilityUtil.sendActionBar(owner, Component.translatable("tensuralotm.fooled.fizzle").withColor(FOOL_COLOR));
                return EventResult.interruptFalse();
            }
            changeable.set(other);
            AbilityUtil.sendActionBar(owner, Component.translatable("tensuralotm.fooled.scrambled", other.getSkill().getName()).withColor(FOOL_COLOR));
            instance = other;
        }

        if (FoolingForms.backfires(owner, instance, mode) || FoolFates.fails(owner, instance, mode)) return EventResult.interruptFalse();

        if (SkillLaws.stops(owner, instance, mode) || RecordedSkills.usedUp(instance)) return EventResult.interruptFalse();
        if (BridgeConfig.GRAFT_TENSURA_SKILLS.get() && !(instance.getSkill() instanceof LotmAbilitySkill)) {
            LivingEntity graftedTo = graftedTo(owner);
            if (graftedTo != null && instance.canActivateSkill(owner, mode) && !instance.onCoolDown(mode)) {
                instance.onPressed(graftedTo, keyNumber, mode);
                instance.markDirty();
                return EventResult.interruptFalse();
            }
        }

        if (!(instance.getSkill() instanceof LotmAbilitySkill) && !instance.onCoolDown(mode) && instance.canActivateSkill(owner, mode)) {
            SignaturePowers.used(owner);
            LesserPowers.pressed(owner, instance);
            if (owner instanceof net.minecraft.server.level.ServerPlayer sp && TurnedPowers.onPress(sp, instance, mode)) return EventResult.interruptFalse();
            SkillLaws.pressed(owner, instance, mode);
            RecordedSkills.witnessed((ServerLevel) owner.level(), owner, instance);
            RecordedSkills.spend(owner, instance);
            FateLink.pressed(owner, instance, mode);
        }

        // Predator, Gluttony and Gourmet eat the characteristic in your hand instead of casting their mist
        if (owner instanceof net.minecraft.server.level.ServerPlayer sp && DevouredPowers.onPress(sp, instance, mode)) {
            return EventResult.interruptFalse();
        }

        // Using a Tensura skill that fits your pathway is acting (LOTM decides if it is one of your Sequence's tasks)
        if (owner instanceof net.minecraft.world.entity.player.Player player && !(instance.getSkill() instanceof LotmAbilitySkill)
                && mode < instance.getModes() && !instance.onCoolDown(mode) && instance.canActivateSkill(owner, mode)) {
            PathwayKinship.onSkillUsed(player, instance.getSkillId());
        }
        return EventResult.pass();
    }

    public static boolean isFooled(LivingEntity entity) {
        if (!entity.hasData(ModAttachments.FOOLING_COMPONENT)) return false;
        FoolingComponent fooling = entity.getData(ModAttachments.FOOLING_COMPONENT);
        return fooling.isFooled();
    }

    private static ManasSkillInstance randomOtherSkill(LivingEntity owner, ManasSkillInstance current, int mode) {
        SkillStorage storage = SkillAPI.getSkillsFrom(owner);
        if (storage == null) return null;
        List<ManasSkillInstance> pool = new ArrayList<>();
        for (ManasSkillInstance i : storage.getLearnedSkills()) {
            if (i.getSkill() == current.getSkill() || mode >= i.getModes()) continue;
            if (i.onCoolDown(mode) || !i.canActivateSkill(owner, mode)) continue;
            pool.add(i);
        }
        return pool.isEmpty() ? null : pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    /** The other end of an active Grafting > Abilities link from this being, unless it resists this time. */
    private static LivingEntity graftedTo(LivingEntity owner) {
        UUID otherId = null;
        try {
            for (Pair<UUID, UUID> pair : GraftingAbilityAccessor.tensuralotm$abilityPairs()) {
                if (owner.getUUID().equals(pair.getA())) {
                    otherId = pair.getB();
                    break;
                }
            }
            if (otherId == null) return null;
            ServerLevel level = (ServerLevel) owner.level();
            Entity other = level.getEntity(otherId);
            if (!(other instanceof LivingEntity living) || !living.isAlive()) return null;
            UUID casterId = GraftingAbilityAccessor.tensuralotm$abilityCasters().get(owner.getUUID());
            Entity caster = casterId == null ? null : level.getEntity(casterId);
            if (caster instanceof LivingEntity c
                    && ThreadLocalRandom.current().nextDouble() < AbilityUtil.getSequenceResistanceFactor(c, owner)) {
                return null; // resisted the graft this time, like LOTM's own abilities
            }
            return living;
        } catch (RuntimeException e) {
            return null; // LOTM changed its grafting internals: leave casts alone
        }
    }

    private SkillCastLink() {}
}
