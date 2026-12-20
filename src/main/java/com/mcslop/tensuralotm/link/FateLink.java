package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.skill.SkillFx;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.AbilityUseEvent;
import de.jakob.lotm.damage.ModDamageTypes;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.registry.skill.UniqueSkills;
import io.github.manasmods.tensura.ability.SkillUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Seer and Tuner meet the Beyonders' fate, Bewilder commands both mods' followers, and the sins feed the Abyss and the Demoness. */
public final class FateLink {
    private FateLink() {}

    private static final int SECOND = 20, MINUTE = 1200;
    /** On the player: the game time from which fate may be cheated again. */
    private static final String CHEATED = "tensuralotm_fate";
    private static final String FORESEEN = "foreseen";
    private static final int REST = 10 * MINUTE;
    private static final int COLOR = 0xc8d4ff;

    private static void say(LivingEntity to, int color, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.fate." + key, args).withColor(color));
    }

    private static boolean has(LivingEntity e, ManasSkill skill) {
        var skills = SkillAPI.getSkillsFrom(e);
        return skills != null && skills.getSkill(skill).filter(i -> i.getMastery() >= 0).isPresent();
    }

    private static boolean foresees(ServerPlayer p) {
        return p.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.FUTURE_VISION)) || SkillUtils.isSkillToggled(p, UniqueSkills.SEER.get());
    }

    /** Losing control is no blow. */
    private static boolean beyonderDamage(DamageSource source) {
        return source.typeHolder().unwrapKey().map(k -> k.location().getNamespace().equals("lotmcraft")).orElse(false) && !source.is(ModDamageTypes.LOOSING_CONTROL);
    }

    // ---- Seer and Tuner --------------------------------------------------------------------------------------------------------------------
    /** Abilities that meddle with luck and fate are felt wherever they are aimed, all others when they are meant for you. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUse(AbilityUseEvent event) {
        LivingEntity by = event.getEntity();
        Ability a = event.getAbility();
        if (by == null || a == null || !BridgeConfig.FORESIGHT.get() || !(by.level() instanceof ServerLevel level)) return;
        boolean fate = a.getRequirements().containsKey("wheel_of_fortune");
        for (ServerPlayer p : level.players()) {
            if (p == by || p.distanceTo(by) > 48 || !foresees(p) || Allegiance.sameSide(p, by)) continue;
            boolean atYou = by instanceof Mob m && m.getTarget() == p || by.getLookAngle().dot(p.getEyePosition().subtract(by.getEyePosition()).normalize()) > 0.94;
            if (!fate && !atYou) continue;
            SignaturePowers.mark(FORESEEN, p, by, 3 * SECOND, 0);
            say(p, COLOR, "foreseen", by.getName(), a.getName());
            p.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, 1.6f);
        }
    }

    /** Who saw it coming steps half out of the way, once. */
    @SubscribeEvent
    public static void onHit(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !(event.getSource().getEntity() instanceof LivingEntity by) || !beyonderDamage(event.getSource())
                || !by.getUUID().equals(SignaturePowers.markedBy(FORESEEN, p)) || !p.hasEffect(TensuraMobEffects.getReference(TensuraMobEffects.FUTURE_VISION))) return;
        SignaturePowers.mark(FORESEEN, p, by, -1, 0);
        event.setAmount(event.getAmount() * 0.5f);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer p) || !BridgeConfig.FORESIGHT.get() || !beyonderDamage(event.getSource())) return;
        boolean tuner = has(p, UniqueSkills.TUNER.get());
        if (!tuner && !has(p, UniqueSkills.SEER.get())) return;
        int rest = tuner ? REST : 3 * REST;
        long time = p.server.overworld().getGameTime(), ready = p.getPersistentData().getLong(CHEATED);
        if (ready > time && ready - time <= 3L * REST) return;
        p.getPersistentData().putLong(CHEATED, time + rest);
        event.setCanceled(true);
        p.setHealth(Math.max(1, p.getMaxHealth() * (tuner ? 0.4f : 0.15f)));
        p.invulnerableTime = 2 * SECOND;
        var luck = p.getData(ModAttachments.LUCK_COMPONENT.get());
        luck.setLuck(luck.getLuck() - 200);                                                                  // a price, which no ward against bad luck turns aside
        com.mcslop.tensuralotm.link.PowerLooks.blessed(p);
        p.level().playSound(null, p.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.8f, 1.5f);
        p.sendSystemMessage(Component.translatable("tensuralotm.fate.survived", rest / MINUTE).withColor(COLOR));
    }

    // ---- Bewilder -----------------------------------------------------------------------------------------------------------------------------
    /** Whoever Bewilder is turned on has your followers of both mods upon them, unless they just became one. */
    private static void sendFollowers(ServerPlayer p) {
        LivingEntity t = SignaturePowers.target(p, AbilityUtil.getTargetEntity(p, 20, 1));
        if (t == null) return;
        SignaturePowers.later(2, () -> {
            if (!t.isAlive() || !p.isAlive() || t.level() != p.level() || Allegiance.sameSide(p, t)) return;
            List<Mob> sent = p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32), m -> m != t && m.isAlive() && p.getUUID().equals(Allegiance.master(m)));
            for (Mob m : sent) MarionetteLink.setTarget(m, t);
            if (!sent.isEmpty()) say(p, COLOR, "sent", sent.size(), t.getName());
        });
    }

    // ---- the sins ---------------------------------------------------------------------------------------------------------------------------------
    static final String SIN = "tensuralotm_sin";
    private static final int MOST = 5, LASTS = 30 * SECOND;
    private static final float LEAST_SANITY = 0.15f;

    private record Sin(int stacks, long until) {}

    private static final Map<UUID, Sin> SINS = new HashMap<>();

    public static int sins(LivingEntity e) {
        Sin s = SINS.get(e.getUUID());
        return s == null || s.until < SignaturePowers.now() ? 0 : s.stacks;
    }

    /** 0: no sin or not their pathway, 1: a sin, 2: one that is their pathway's very own. */
    private static int sin(String pathway, ManasSkill skill) {
        boolean abyss = pathway.equals("abyss"), demoness = pathway.equals("demoness");
        if (!abyss && !demoness) return 0;
        if (skill == UniqueSkills.WRATH.get() || skill == UniqueSkills.GREED.get()) return abyss ? 2 : 1;
        if (skill == UniqueSkills.LUST.get() || skill == UniqueSkills.ENVY.get()) return demoness ? 2 : 1;
        return skill == UniqueSkills.SLOTH.get() ? 1 : 0;
    }

    private static void sinned(ServerPlayer p, ManasSkill skill) {
        String pathway = BeyonderData.getPathway(p);
        int how = sin(pathway, skill);
        if (how == 0) return;
        int stacks = Math.min(MOST, sins(p) + how);
        var sanity = p.getData(ModAttachments.SANITY_COMPONENT.get());
        float price = p.hasInfiniteMaterials() ? 0 : 0.01f + 0.008f * stacks;
        if (sanity.getSanity() - price < LEAST_SANITY) {
            say(p, SkillFx.color(pathway), "sin_refused");
            return;
        }
        if (price > 0) sanity.increaseSanityAndSyncIgnoreSequence(-price, p);
        SINS.put(p.getUUID(), new Sin(stacks, SignaturePowers.now() + LASTS));
        var powers = p.getData(ModAttachments.MULTIPLIER_MODIFIER_COMPONENT.get());
        powers.modifiers.remove(SIN);
        powers.addMultiplier(SIN, 1 + 0.1f * stacks);
        p.serverLevel().sendParticles(ParticleTypes.CRIMSON_SPORE, p.getX(), p.getY(0.6), p.getZ(), 10 + 6 * stacks, 0.5, 0.7, 0.5, 0.02);
        say(p, SkillFx.color(pathway), "sinned", 10 * stacks);
    }

    private static void forgive(LivingEntity e) {
        SINS.remove(e.getUUID());
        if (e.hasData(ModAttachments.MULTIPLIER_MODIFIER_COMPONENT.get())) e.getData(ModAttachments.MULTIPLIER_MODIFIER_COMPONENT.get()).modifiers.remove(SIN);
    }

    // ---- presses and ticks -----------------------------------------------------------------------------------------------------------------------
    static void pressed(LivingEntity e, ManasSkillInstance i, int mode) {
        if (!(e instanceof ServerPlayer p) || i.getMastery() < 0) return;
        if (BridgeConfig.SINS_FEED.get() && BeyonderData.isBeyonder(p)) sinned(p, i.getSkill());
        if (BridgeConfig.SHARED_ALLEGIANCE.get() && i.getSkill() == UniqueSkills.BEWILDER.get() && mode <= 1) sendFollowers(p);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Sin s = SINS.get(p.getUUID());
        if (s != null && s.until < SignaturePowers.now()) forgive(p);
        if (p.tickCount % (10 * SECOND) != 0 || !BridgeConfig.FORESIGHT.get()) return;
        boolean tuner = has(p, UniqueSkills.TUNER.get());
        int most = tuner ? 250 : foresees(p) ? 75 : 0;
        if (most > 0) AbilityUtil.addTargetLuckWithMax(p, p, tuner ? 10 : 5, Math.max(most, p.getData(ModAttachments.LUCK_COMPONENT.get()).getLuck()));
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        forgive(event.getEntity());                                                                          // the strength was saved with them, its end was not
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getOriginal().getPersistentData().contains(CHEATED)) event.getEntity().getPersistentData().putLong(CHEATED, event.getOriginal().getPersistentData().getLong(CHEATED));
        forgive(event.getEntity());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        SINS.clear();
    }
}
