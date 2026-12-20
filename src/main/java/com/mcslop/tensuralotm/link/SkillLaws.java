package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.mixin.ProhibitionAccess;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import com.mcslop.tensuralotm.skill.SkillFx;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.core.AbilityUsedEvent;
import de.jakob.lotm.beyonders.abilities.justiciar.ProhibitionAbility;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.TensuraSkill;
import io.github.manasmods.tensura.damage.TensuraDamageSource;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Justiciar's laws and the Wheel of Fortune's luck, as far as Tensura's skills go. Players press their skills, so a press can be
 * stopped. Tensura's creatures never do: whoever their skills would hit is spared instead.
 */
public final class SkillLaws {
    private SkillLaws() {}

    private static final int SECOND = 20;
    private static final String WEAK = "law_weak", STRONG = "law_strong", SEALED = "law_sealed", ROLLED = "luck_rolled", FIZZLES = "luck_fizzles";
    private static final double LAW_RADIUS = 40;
    private static final Map<UUID, ResourceLocation> LAST = new HashMap<>();

    private static void say(LivingEntity to, String pathway, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.laws." + key, args).withColor(SkillFx.color(pathway)));
    }

    // ---- whose skill is it ---------------------------------------------------------------------------------------------------------
    /** Is this harm done by one of Tensura's skills, and not by a blow, an arrow or a Beyonder's ability? */
    static boolean isSkill(DamageSource source, LivingEntity by) {
        if (source.typeHolder().unwrapKey().map(k -> k.location().getNamespace().equals("lotmcraft")).orElse(false)) return false;
        TensuraDamageSource t = (TensuraDamageSource) (Object) source;
        ManasSkillInstance with = t.tensura$getAbilityInstance();
        if (with != null) return !(with.getSkill() instanceof LotmAbilitySkill);
        return t.tensura$getMagicType() != null || t.tensura$getElement() != null
                || source.getDirectEntity() != by && BuiltInRegistries.ENTITY_TYPE.getKey(by.getType()).getNamespace().equals("tensura");
    }

    /** "No Beyonder powers here" stands for Tensura's skills as well. */
    public static boolean forbidden(LivingEntity e) {
        if (!BridgeConfig.PROHIBITION_STOPS_SKILLS.get() || ProhibitionAbility.ACTIVE_ZONES.isEmpty() || !(e.level() instanceof ServerLevel level)) return false;
        int sequence = BeyonderData.isBeyonder(e) ? BeyonderData.getSequence(e) : PowerLadder.equivalentSequence(e);
        return ProhibitionAccess.tensuralotm$holds(e.position(), level, ProhibitionAbility.ProhibitionType.BEYONDER_ABILITIES, sequence);
    }

    // ---- players ---------------------------------------------------------------------------------------------------------------------
    /** Asked by SkillCastLink before a skill of Tensura's goes off. True if it does not. */
    static boolean stops(LivingEntity e, ManasSkillInstance i, int mode) {
        if (i.getSkill() instanceof LotmAbilitySkill || mode >= i.getModes() || i.onCoolDown(mode)) return false;
        if (BridgeConfig.LAW_REACHES_SKILLS.get() && DefenceSeal.isSealed(e, i)) {                            // a sealed skill already refuses to be activated
            say(e, "justiciar", "sealed_skill", i.getSkill().getName());
            return true;
        }
        if (!i.canActivateSkill(e, mode)) return false;
        if (forbidden(e)) {
            say(e, "justiciar", "forbidden");
            fizzle(e);
            return true;
        }
        if (EmperorPowers.outlawed(e) || EmperorPowers.decays(e)) {
            fizzle(e);
            return true;
        }
        return unlucky(e, i, mode);
    }

    /** Told by SkillCastLink when it does go off. */
    static void pressed(LivingEntity e, ManasSkillInstance i, int mode) {
        LAST.put(e.getUUID(), i.getSkillId());
        double chance = freeChance(luck(e));
        if (chance <= 0 || e.getRandom().nextDouble() >= chance || !(i.getSkill() instanceof TensuraSkill s)) return;
        double magicules = s.getMagiculeCost(e, i, mode), aura = s.getAuraCost(e, i, mode);
        if (magicules <= 0 && aura <= 0) return;
        SignaturePowers.later(1, () -> refund(e, magicules, aura));
    }

    private static void refund(LivingEntity e, double magicules, double aura) {
        var existence = TensuraStorages.getExistenceFrom(e);
        if (existence == null || !e.isAlive()) return;
        if (magicules > 0) existence.setMagicule(Math.max(existence.getMagicule(), Math.min(EnergyHelper.getMaxMagicule(e), existence.getMagicule() + magicules)));
        if (aura > 0) existence.setAura(Math.max(existence.getAura(), Math.min(EnergyHelper.getMaxAura(e), existence.getAura() + aura)));
        existence.markDirty();
        say(e, "wheel_of_fortune", "free");
    }

    // ---- luck ------------------------------------------------------------------------------------------------------------------------
    static int luck(LivingEntity e) {
        return BridgeConfig.LUCK_TOUCHES_SKILLS.get() && e.hasData(ModAttachments.LUCK_COMPONENT.get()) ? e.getData(ModAttachments.LUCK_COMPONENT.get()).getLuck() : 0;
    }

    /** LOTMCraft's own steps of misfortune. */
    public static double misfireChance(int luck) {
        return luck <= -4000 ? 0.5 : luck <= -1000 ? 0.35 : luck <= -500 ? 0.2 : luck <= -150 ? 0.1 : 0;
    }

    public static double freeChance(int luck) {
        return luck >= 4000 ? 0.4 : luck >= 1000 ? 0.25 : luck >= 500 ? 0.15 : luck >= 250 ? 0.1 : luck >= 75 ? 0.05 : 0;
    }

    private static boolean unlucky(LivingEntity e, ManasSkillInstance i, int mode) {
        int luck = luck(e);
        double chance = misfireChance(luck);
        if (chance <= 0 || e.getRandom().nextDouble() >= chance) return false;
        i.setCoolDown(Math.max(i.getCoolDown(mode), luck <= -1000 ? 15 : 8), mode);
        i.markDirty();
        misfire(e, luck);
        return true;
    }

    private static void misfire(LivingEntity e, int luck) {
        fizzle(e);
        if (luck <= -1000 && e.getRandom().nextBoolean()) {
            SignaturePowers.strike(e, e, Math.min(SignaturePowers.share(e, 0.06), e.getHealth() - 1));      // bad luck alone kills nobody
            say(e, "wheel_of_fortune", "hit_yourself");
        } else {
            say(e, "wheel_of_fortune", "misfire");
        }
    }

    private static void fizzle(LivingEntity e) {
        if (!(e.level() instanceof ServerLevel level)) return;
        com.mcslop.tensuralotm.link.PowerLooks.mist(level, e.getBoundingBox().getCenter(), 0.7);
        level.playSound(null, e.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6f, 1.4f);
    }

    // ---- what a skill does -------------------------------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHit(LivingIncomingDamageEvent event) {
        LivingEntity hit = event.getEntity();
        if (event.isCanceled() || !(hit.level() instanceof ServerLevel level) || !(event.getSource().getEntity() instanceof LivingEntity by) || by == hit || !isSkill(event.getSource(), by)) return;
        TensuraDamageSource source = (TensuraDamageSource) (Object) event.getSource();
        ManasSkillInstance with = source.tensura$getAbilityInstance();
        if (!(by instanceof Player)) {
            if (with != null) LAST.put(by.getUUID(), with.getSkillId());
            if (SignaturePowers.isMarked(SEALED, by) || forbidden(by) || fails(by)) {
                com.mcslop.tensuralotm.link.PowerLooks.mist(level, hit.getBoundingBox().getCenter(), 0.7);
                event.setCanceled(true);
                return;
            }
            if (with != null) RecordedSkills.witnessed(level, by, with);
        }
        if (SignaturePowers.isMarked(WEAK, by)) event.setAmount(event.getAmount() * 0.25f);
        if (SignaturePowers.isMarked(STRONG, by)) event.setAmount(event.getAmount() * 2.5f);
    }

    /** One throw of the dice for a whole volley. */
    private static boolean fails(LivingEntity e) {
        int luck = luck(e);
        double chance = misfireChance(luck);
        if (chance <= 0) return false;
        if (!SignaturePowers.isMarked(ROLLED, e)) {
            SignaturePowers.mark(ROLLED, e, e, SECOND / 2, 0);
            if (e.getRandom().nextDouble() < chance) {
                SignaturePowers.mark(FIZZLES, e, e, SECOND / 2, 0);
                misfire(e, luck);
            }
        }
        return SignaturePowers.isMarked(FIZZLES, e);
    }

    // ---- the laws --------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onUsed(AbilityUsedEvent event) {
        if (event.getAbility() == null || !event.getAbility().getId().equals("law_ability") || !(event.getEntity() instanceof ServerPlayer p) || !BridgeConfig.LAW_REACHES_SKILLS.get()) return;
        law(event.getLevel(), p, SignaturePowers.form(p, event.getAbility()));
    }

    /** 0 and 1 hold for everyone, the lawgiver too, as they do for Beyonders. 3 takes away the last skill of whom they look at. */
    public static void law(ServerLevel level, LivingEntity by, int mode) {
        switch (mode) {
            case 0, 1 -> {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, by.getBoundingBox().inflate(LAW_RADIUS), e -> e.isAlive() && e.distanceTo(by) <= LAW_RADIUS)) {
                    SignaturePowers.mark(mode == 0 ? WEAK : STRONG, e, by, mode == 0 ? 30 * SECOND : 60 * SECOND, 0);
                }
            }
            case 3 -> {
                LivingEntity t = AbilityUtil.getTargetEntity(by, 20, 1.5f);
                if (t != null) seal(by, t);
            }
            default -> {}
        }
    }

    private static void seal(LivingEntity by, LivingEntity t) {
        if (PowerLadder.rank(t) > PowerLadder.rank(by) + 2) {
            say(by, "justiciar", "too_great", t.getName());
            return;
        }
        ResourceLocation last = LAST.get(t.getUUID());
        int ticks = 120 * SECOND;
        if (t instanceof Player) {
            if (last == null) return;
            DefenceSeal.seal(t, last, ticks);
        } else {                                                                                             // a creature has no list of skills to choose from: all it throws is gone
            SignaturePowers.mark(SEALED, t, by, PathwayCounters.isTensuraBoss(t) ? ticks / 4 : ticks, 0);
            if (last != null) DefenceSeal.seal(t, last, ticks);
        }
        var skill = last == null ? null : SkillAPI.getSkillRegistry().get(last);
        if (skill == null) {
            say(by, "justiciar", "sealed_creature", t.getName());
            return;
        }
        say(by, "justiciar", "sealed_by", skill.getName(), t.getName());
        say(t, "justiciar", "sealed_skill", skill.getName());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        LAST.clear();
    }
}
