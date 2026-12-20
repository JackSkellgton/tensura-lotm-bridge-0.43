package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.skill.AbilityCast;
import com.mcslop.tensuralotm.skill.BridgeSkills;
import com.mcslop.tensuralotm.skill.LotmAbilitySkill;
import com.mojang.datafixers.util.Pair;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.attachments.MultiplierModifierComponent;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.AbilityUsedEvent;
import de.jakob.lotm.beyonders.abilities.core.ToggleAbility;
import de.jakob.lotm.effect.ModEffects;
import de.jakob.lotm.network.packets.toClient.SyncLivingEntityBeyonderDataPacket;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.registry.skill.UniqueSkills;
import io.github.manasmods.tensura.util.EnergyHelper;
import io.github.manasmods.tensura.ability.SkillHelper;
import io.github.manasmods.tensura.ability.SkillUtils;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** What four of Tensura's Unique Skills do to Beyonders: Usurper and Pride take their abilities, Reverser turns their curses, Falsifier hides from them. */
public final class TurnedPowers {
    private TurnedPowers() {}

    private static final int SECOND = 20, MINUTE = 1200;
    private static final int COLOR = 0x8a4fd0;

    private static void say(LivingEntity to, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.turned." + key, args).withColor(COLOR));
    }

    @Nullable
    private static ManasSkillInstance learned(LivingEntity e, ManasSkill skill) {
        var skills = SkillAPI.getSkillsFrom(e);
        return skills == null ? null : skills.getSkill(skill).filter(i -> i.getMastery() >= 0).orElse(null);
    }

    // ---- Usurper and Pride -------------------------------------------------------------------------------------------------------------
    private record Cast(Ability ability, String pathway, int sequence, long at) {}

    private record Hit(UUID by, Cast cast, long at) {}

    private static final Map<UUID, Cast> CAST = new HashMap<>();
    private static final Map<UUID, Hit> HIT = new HashMap<>();

    @SubscribeEvent
    public static void onUsed(AbilityUsedEvent event) {
        LivingEntity by = event.getEntity();
        if (by == null || event.getAbility() == null || !BridgeConfig.COPY_ABILITIES.get() || !BeyonderData.isBeyonder(by)) return;
        Cast cast = new Cast(event.getAbility(), BeyonderData.getPathway(by), BeyonderData.getSequence(by), SignaturePowers.now());
        CAST.put(by.getUUID(), cast);
        if (event.getAbilityTarget() instanceof ServerPlayer victim && victim != by) struck(victim, by, cast);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer victim) || !(event.getSource().getEntity() instanceof LivingEntity by) || by == victim || CAST.isEmpty()
                || !event.getSource().typeHolder().unwrapKey().map(k -> k.location().getNamespace().equals("lotmcraft")).orElse(false)) return;
        Cast cast = CAST.get(by.getUUID());
        if (cast != null && SignaturePowers.now() - cast.at <= 5 * SECOND) struck(victim, by, cast);
    }

    private static void struck(ServerPlayer victim, LivingEntity by, Cast cast) {
        HIT.put(victim.getUUID(), new Hit(by.getUUID(), cast, SignaturePowers.now()));
        ManasSkillInstance pride = learned(victim, UniqueSkills.PRIDE.get());
        if (pride == null || pride.onCoolDown(0) || !pride.canInteractSkill(victim) || lesson(victim, cast) == null) return;
        pride.setCoolDown(10, 0);
        pride.markDirty();
        if (victim.getRandom().nextFloat() < (pride.isMastered(victim) ? 0.5f : 0.25f) && learn(victim, cast, pride.isMastered(victim) ? 3600 : 1800)) pride.addMasteryPoint(victim);
    }

    /** The skill that stands for this ability, if it can be taken and is not known yet. */
    @Nullable
    private static LotmAbilitySkill lesson(ServerPlayer p, Cast cast) {
        Ability a = cast.ability;
        if (!a.canBeCopied || a.cannotBeStolen || !a.canBeUsedInArtifact || a instanceof ToggleAbility || a.hasHold() || AbilityCast.forms(p, a) == 0 || a.hasAbility(p, false)) return null;
        LotmAbilitySkill skill = BridgeSkills.forAbility(a.getId());
        return skill == null || SkillAPI.getSkillsFrom(p).getSkill(skill).isPresent() ? null : skill;
    }

    private static boolean learn(ServerPlayer p, Cast cast, int seconds) {
        LotmAbilitySkill skill = lesson(p, cast);
        if (skill == null) return false;
        ManasSkillInstance copy = skill.createDefaultInstance();
        copy.setMastery(0);
        int sequence = Math.min(9, Math.max(cast.sequence, PowerLadder.equivalentSequence(p) - 1));          // an angel's hand does not fit a mortal's
        DevouredPowers.stamp(copy, cast.pathway, sequence);
        if (!SkillHelper.learnSkill(p, copy, seconds, null)) return false;
        p.level().playSound(null, p.blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1, 0.8f);
        com.mcslop.tensuralotm.link.PowerLooks.mist(p);
        p.sendSystemMessage(Component.translatable("tensuralotm.turned.copied", skill.getColoredName(), seconds / 60).withColor(COLOR));
        StolenSkills.slot(p, skill, "tensuralotm.turned");
        return true;
    }

    /** Usurper, pressed within ten seconds of being hit by a Beyonder's ability: 0 takes it away from them, 1 copies it. True if it did. */
    private static boolean usurp(ServerPlayer p, ManasSkillInstance i, int mode) {
        Hit hit = HIT.get(p.getUUID());
        if (mode > 1 || hit == null || SignaturePowers.now() - hit.at > 10 * SECOND || !(p.serverLevel().getEntity(hit.by) instanceof LivingEntity by) || !by.isAlive() || lesson(p, hit.cast) == null) return false;
        LivingEntity aimed = AbilityUtil.getTargetEntity(p, 10, 1);
        if (aimed != null && aimed != by) return false;
        HIT.remove(p.getUUID());
        if (EnergyHelper.isOutOfEnergy(p, i, mode)) return true;
        i.setCoolDown(mode == 0 ? 60 : 20, mode);
        i.markDirty();
        if (p.getRandom().nextFloat() >= (i.isMastered(p) ? 0.9f : 0.6f) || mode == 0 && PowerLadder.rank(by) > PowerLadder.rank(p) + 1) {
            say(p, "slipped");
            return true;
        }
        if (learn(p, hit.cast, i.isMastered(p) ? 1200 : 600)) {
            i.addMasteryPoint(p);
            if (mode == 0) {
                by.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT.get()).disableSpecificAbilityForTime(hit.cast.ability.getId(), "tensuralotm_usurped", MINUTE);
                say(by, "robbed", hit.cast.ability.getName());
            }
        }
        return true;
    }

    // ---- Reverser --------------------------------------------------------------------------------------------------------------------------
    /** LOTMCraft's passing curses and blessings on a Beyonder's power. Those that last are nobody's to turn. */
    private static final Set<String> CURSES = Set.of("law_weaken", "deceit", "night_domain_debuff", "poem_multiplier_reduction", "sealed", "sword_of_darkness_multiplier_reduction", "tumble",
            "punishment_debuff", "prophecy", "return_to_earth", "hair_entanglement_multiplier_reduction"),
            BLESSINGS = Set.of("law_enhance", "night_domain_buff", "order_sacrifice_boost", "punishment_buff", "source_of_wrath", "war_cry", "war_song", "child_of_oak", FateLink.SIN);

    @Nullable
    public static Pair<Holder<MobEffect>, Float> blessingFor(Holder<MobEffect> e) {
        if (!BridgeConfig.REVERSE_CURSES.get()) return null;
        if (is(e, ModEffects.LOOSING_CONTROL) || is(e, ModEffects.FEAR)) return Pair.of(TensuraMobEffects.getReference(TensuraMobEffects.INSPIRATION), 1f);
        if (is(e, ModEffects.MENTAL_PLAGUE)) return Pair.of(ModEffects.INCREASED_INTELLIGENCE, 1f);
        if (is(e, ModEffects.ASLEEP) || is(e, ModEffects.DISEASE) || is(e, ModEffects.PLAGUE)) return Pair.of(MobEffects.REGENERATION, 1f);
        if (is(e, ModEffects.REVERSED_CONTROLS) || is(e, ModEffects.FROSTBITE) || is(e, ModEffects.FROST_SEALED)) return Pair.of(MobEffects.MOVEMENT_SPEED, 1f);
        if (is(e, ModEffects.BLACK_FLAME)) return Pair.of(MobEffects.FIRE_RESISTANCE, 1f);
        if (is(e, ModEffects.PETRIFYING) || is(e, ModEffects.PETRIFICATION)) return Pair.of(MobEffects.DAMAGE_RESISTANCE, 1f);
        if (is(e, MobEffects.UNLUCK)) return Pair.of(MobEffects.LUCK, 1f);
        return null;
    }

    @Nullable
    public static Pair<Holder<MobEffect>, Float> curseFor(Holder<MobEffect> e) {
        if (!BridgeConfig.REVERSE_CURSES.get()) return null;
        if (is(e, ModEffects.COMBAT_MASTERY) || is(e, ModEffects.VIGOR)) return Pair.of(MobEffects.WEAKNESS, 1f);
        if (is(e, ModEffects.INCREASED_INTELLIGENCE)) return Pair.of(ModEffects.MENTAL_PLAGUE, 1f);
        if (is(e, ModEffects.HARDENED) || is(e, ModEffects.BONE_PLATED)) return Pair.of(TensuraMobEffects.getReference(TensuraMobEffects.FRAGILITY), 1f);
        if (is(e, ModEffects.HYMN_OF_COURAGE)) return Pair.of(TensuraMobEffects.getReference(TensuraMobEffects.FEAR), 1f);
        if (is(e, ModEffects.HYMN_OF_RECOVERY)) return Pair.of(MobEffects.WITHER, 1f);
        if (is(e, ModEffects.CONCEALMENT)) return Pair.of(MobEffects.GLOWING, 1f);
        if (is(e, MobEffects.LUCK)) return Pair.of(MobEffects.UNLUCK, 1f);
        return null;
    }

    private static boolean is(Holder<MobEffect> a, Holder<MobEffect> b) {
        return a.value() == b.value();
    }

    /** Luck and the power of a Beyonder's abilities, which are no effects. @return whether there was anything to turn */
    public static boolean turn(LivingEntity e, boolean toGood) {
        boolean turned = false;
        if (e.hasData(ModAttachments.LUCK_COMPONENT.get())) {
            var luck = e.getData(ModAttachments.LUCK_COMPONENT.get());
            int now = luck.getLuck();
            if (toGood ? now < 0 : now > 0) {
                luck.setLuck(Math.max(-1000, Math.min(1000, -now)));
                turned = true;
            }
        }
        if (e.hasData(ModAttachments.MULTIPLIER_MODIFIER_COMPONENT.get())) {
            for (var entry : e.getData(ModAttachments.MULTIPLIER_MODIFIER_COMPONENT.get()).modifiers.entrySet()) {
                float by = entry.getValue().multiplier();
                if (!(toGood ? CURSES : BLESSINGS).contains(entry.getKey()) || (toGood ? by >= 1 : by <= 1) || by <= 0) continue;
                entry.setValue(new MultiplierModifierComponent.MultiplierModifier(toGood ? Math.min(1.5f, 1 / by) : Math.max(0.5f, 1 / by), entry.getValue().amount()));
                turned = true;
            }
        }
        return turned;
    }

    private static void reverse(ServerPlayer p, int mode) {
        LivingEntity target = AbilityUtil.getTargetEntity(p, 3, 1);
        LivingEntity whom = mode == 1 && target == null ? p : target;
        if (whom == null || mode == 2 && PowerLadder.rank(whom) > PowerLadder.rank(p) + 1 || !turn(whom, mode == 1)) return;
        if (mode == 1) com.mcslop.tensuralotm.link.PowerLooks.blessed(whom);
        else com.mcslop.tensuralotm.link.PowerLooks.mist(whom);
        say(p, mode == 1 ? "blessed" : "cursed", whom.getName());
    }

    // ---- Falsifier ---------------------------------------------------------------------------------------------------------------------------
    private static final List<String> MASKS = List.of("fool", "sun", "visionary", "darkness", "twilight_giant", "mother");
    private static final Set<UUID> MASKED = new HashSet<>();

    static boolean falsified(LivingEntity e) {
        return BridgeConfig.FALSIFIER_HIDES.get() && e.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.FALSIFIER));
    }

    /** Is this one hidden from that viewer? Those two ranks above see through it. */
    public static boolean deceives(LivingEntity hidden, LivingEntity viewer) {
        return hidden != viewer && falsified(hidden) && PowerLadder.rank(viewer) < PowerLadder.rank(hidden) + 2;
    }

    /** Against LOTMCraft's divination. */
    public static int concealment(ServerPlayer p) {
        return !falsified(p) ? 0 : SkillUtils.isSkillMastered(p, UniqueSkills.FALSIFIER.get()) ? 16 : 10;
    }

    /** The pathway that others are told of, at Sequence 9. Never the true one. */
    public static String mask(LivingEntity e) {
        int n = Math.floorMod(e.getUUID().hashCode(), MASKS.size());
        return MASKS.get(n).equals(BeyonderData.getPathway(e)) ? MASKS.get((n + 1) % MASKS.size()) : MASKS.get(n);
    }

    /** LOTMCraft never tells anyone else's game what a player is, so whoever looks closely is told a lie here. */
    private static void wearMask(ServerPlayer p) {
        boolean on = falsified(p);
        if (!on && !MASKED.contains(p.getUUID())) return;
        if (on) MASKED.add(p.getUUID());
        else MASKED.remove(p.getUUID());
        PacketDistributor.sendToPlayersTrackingEntity(p, on ? new SyncLivingEntityBeyonderDataPacket(p.getId(), mask(p), 9, BeyonderData.getMaxSpirituality(mask(p), 9))
                : new SyncLivingEntityBeyonderDataPacket(p.getId(), "none", 10, 0));
    }

    // ---- presses and ticks ---------------------------------------------------------------------------------------------------------------------
    /** Asked by SkillCastLink. True if the press is spent on this and Tensura's own use of the skill is not to happen. */
    static boolean onPress(ServerPlayer p, ManasSkillInstance i, int mode) {
        if (i.getMastery() < 0) return false;
        if (i.getSkill() == UniqueSkills.USURPER.get()) return BridgeConfig.COPY_ABILITIES.get() && usurp(p, i, mode);
        if (i.getSkill() == UniqueSkills.REVERSER.get() && mode >= 1 && mode <= 2 && BridgeConfig.REVERSE_CURSES.get()) reverse(p, mode);
        return false;
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (p.tickCount % SECOND == 0) wearMask(p);
        if (p.tickCount % (10 * SECOND) == 0 && BridgeConfig.REVERSE_CURSES.get() && SkillUtils.isSkillToggled(p, UniqueSkills.REVERSER.get())
                && SkillUtils.isSkillMastered(p, UniqueSkills.REVERSER.get())) turn(p, true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        MASKED.remove(event.getEntity().getUUID());
        HIT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        CAST.clear();
        HIT.clear();
        MASKED.clear();
    }
}
