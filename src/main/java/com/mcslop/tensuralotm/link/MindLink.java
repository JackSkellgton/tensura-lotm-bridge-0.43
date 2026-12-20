package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.skill.SkillFx;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.core.AbilityUsedEvent;
import de.jakob.lotm.effect.ModEffects;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.tensura.effect.debuff.SleepEffect;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Minds and dreams. A creature that loses its sanity breaks in stages instead of feeling nothing until it drops dead: it hesitates,
 * then turns on anyone, then runs or obeys whoever broke it. And asleep is asleep, whichever of the two mods did it.
 */
public final class MindLink {
    private MindLink() {}

    private static final int SECOND = 20;
    private static final float HESITATES = 0.6f, RAGES = 0.35f, BREAKS = 0.15f;
    private static final String FROZEN = "mind_frozen";
    private static final int DEEP = 3;                                  // the last level of Drowsiness before it kills

    private static final Map<UUID, Integer> STAGE = new HashMap<>();
    /** The creature -> whom it obeys. */
    private static final Map<UUID, UUID> SERVES = new HashMap<>();
    /** Who used an ability, and when: the likeliest one to have broken a mind nearby. */
    private static final Map<UUID, Long> CAST = new HashMap<>();

    // ---- minds -----------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onUsed(AbilityUsedEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) CAST.put(p.getUUID(), SignaturePowers.now());
    }

    /** Whom this broken creature obeys, or null. */
    @Nullable
    static UUID serves(LivingEntity e) {
        return SERVES.isEmpty() ? null : SERVES.get(e.getUUID());
    }

    /** 0 whole, 1 hesitates, 2 turns on anyone, 3 broken. */
    public static int stage(LivingEntity e) {
        return STAGE.getOrDefault(e.getUUID(), 0);
    }

    private static int stageOf(Mob m) {
        float sanity = m.getData(ModAttachments.SANITY_COMPONENT.get()).getSanity();
        if (stage(m) == 3 && sanity < RAGES) return 3;                                                       // a broken mind takes its time to mend
        int stage = sanity < BREAKS ? 3 : sanity < RAGES ? 2 : sanity < HESITATES ? 1 : 0;
        return PathwayCounters.isTensuraBoss(m) ? Math.min(stage, 1) : stage;
    }

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob m) || m.tickCount % 10 != 0 || !m.hasData(ModAttachments.SANITY_COMPONENT.get()) || !(m.level() instanceof ServerLevel level)
                || !BridgeConfig.MINDS_BREAK.get() || !m.isAlive() || BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).getNamespace().equals("lotmcraft")) return;
        int was = stage(m), stage = stageOf(m);
        if (stage == 0 && was == 0) return;
        if (serves(m) == null && Allegiance.master(m) != null) stage = Math.min(stage, 1);                   // somebody already holds it together
        if (stage != was) changed(level, m, was, stage);
        switch (stage) {
            case 1 -> {
                if (m.getTarget() != null && m.getRandom().nextInt(4) == 0) {
                    SignaturePowers.mark(FROZEN, m, m, SECOND, 0);
                    m.getNavigation().stop();
                }
            }
            case 2 -> {
                if (m.getTarget() == null || m.tickCount % (4 * SECOND) == 0) {
                    level.getEntitiesOfClass(LivingEntity.class, m.getBoundingBox().inflate(12), e -> e != m && e.isAlive() && !(e instanceof Player p && (p.isCreative() || p.isSpectator())))
                            .stream().min(Comparator.comparingDouble(m::distanceToSqr)).ifPresent(e -> MarionetteLink.setTarget(m, e));
                }
            }
            case 3 -> {
                if (serves(m) != null) obey(level, m);
                else flee(level, m);
            }
            default -> {}
        }
    }

    private static void changed(ServerLevel level, Mob m, int was, int stage) {
        if (stage == 0) STAGE.remove(m.getUUID());
        else STAGE.put(m.getUUID(), stage);
        if (stage < 3 && SERVES.remove(m.getUUID()) != null) MarionetteLink.clearTarget(m);
        if (stage <= was) return;
        level.sendParticles(ParticleTypes.SOUL, m.getX(), m.getY(0.9), m.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
        if (stage < 3) return;
        MarionetteLink.clearTarget(m);
        ServerPlayer by = breaker(level, m);
        if (by == null || m.getRandom().nextBoolean() || PowerLadder.rank(m) > PowerLadder.rank(by)) return;
        serve(m, by);
    }

    /** Its will is gone: it does what this one does. */
    public static void serve(Mob m, ServerPlayer by) {
        STAGE.put(m.getUUID(), 3);
        SERVES.put(m.getUUID(), by.getUUID());
        MarionetteLink.clearTarget(m);
        AbilityUtil.sendActionBar(by, Component.translatable("tensuralotm.mind.obeys", m.getName()).withColor(SkillFx.color("visionary")));
    }

    @Nullable
    private static ServerPlayer breaker(ServerLevel level, Mob m) {
        long now = SignaturePowers.now();
        return level.players().stream().filter(p -> now - CAST.getOrDefault(p.getUUID(), -10_000L) < 10 * SECOND && p.distanceTo(m) < 48)
                .min(Comparator.comparingDouble(m::distanceToSqr)).orElse(null);
    }

    private static void obey(ServerLevel level, Mob m) {
        ServerPlayer p = SignaturePowers.owner(level, SERVES.get(m.getUUID()));
        if (p == null || p.level() != level) return;
        LivingEntity foe = p.getLastHurtMob();
        if (foe == null || !foe.isAlive() || p.tickCount - p.getLastHurtMobTimestamp() > 15 * SECOND) foe = p.getLastHurtByMob();
        if (foe != null && foe != m && foe.isAlive() && foe.level() == level && !Allegiance.sameSide(m, foe)) {
            if (m.getTarget() != foe) MarionetteLink.setTarget(m, foe);
        } else {
            if (m.getTarget() != null) MarionetteLink.clearTarget(m);
            if (m.distanceTo(p) > 6) m.getNavigation().moveTo(p, 1.1);
        }
    }

    private static void flee(ServerLevel level, Mob m) {
        if (m.getTarget() != null) MarionetteLink.clearTarget(m);
        Player from = level.getNearestPlayer(m, 24);
        if (from == null || !(m instanceof PathfinderMob walker) || !m.getNavigation().isDone()) return;
        Vec3 away = DefaultRandomPos.getPosAway(walker, 16, 7, from.position());
        if (away != null) m.getNavigation().moveTo(away.x, away.y, away.z, 1.3);
    }

    /** While it hesitates, nothing it does lands. */
    @SubscribeEvent
    public static void onHit(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof Mob m && m != event.getEntity() && SignaturePowers.isMarked(FROZEN, m)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob m)) return;
        STAGE.remove(m.getUUID());
        SERVES.remove(m.getUUID());
        MIRRORED.remove(m.getUUID());
    }

    // ---- dreams ---------------------------------------------------------------------------------------------------------------------
    /** Those who sleep in both mods because one of them put them to sleep. */
    private static final Set<UUID> MIRRORED = new HashSet<>();

    private static Holder<MobEffect> sleep() {
        return TensuraMobEffects.getReference(TensuraMobEffects.SLEEP);
    }

    private static Holder<MobEffect> drowsiness() {
        return TensuraMobEffects.getReference(TensuraMobEffects.DROWSINESS);
    }

    /** Does Tensura say that this one sleeps? */
    public static boolean sleeps(LivingEntity e) {
        return BridgeConfig.SHARED_SLEEP.get() && SleepEffect.isForcedSleeping(e);
    }

    private static boolean concerns(@Nullable MobEffectInstance i) {
        return i != null && (i.is(ModEffects.ASLEEP) || i.is(sleep()) || i.is(drowsiness()) && i.getAmplifier() >= DEEP);
    }

    @SubscribeEvent
    public static void onAdded(MobEffectEvent.Added event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide() || !BridgeConfig.SHARED_SLEEP.get() || !concerns(event.getEffectInstance())) return;
        SignaturePowers.later(0, () -> share(e));                                                            // effects may be walked through right now
    }

    private static void share(LivingEntity e) {
        if (!e.isAlive()) return;
        MobEffectInstance lotm = e.getEffect(ModEffects.ASLEEP), tensura = e.getEffect(sleep()), drowsy = e.getEffect(drowsiness());
        if (tensura == null && concerns(drowsy)) tensura = drowsy;
        if (lotm == null && tensura != null) {
            if (e.addEffect(new MobEffectInstance(ModEffects.ASLEEP, tensura.getDuration(), 0, false, false, false))) MIRRORED.add(e.getUUID());
        } else if (lotm != null && tensura == null) {
            if (e.addEffect(new MobEffectInstance(sleep(), lotm.getDuration(), 0, false, false, false))) MIRRORED.add(e.getUUID());
        }
    }

    @SubscribeEvent
    public static void onRemoved(MobEffectEvent.Remove event) {
        woken(event.getEntity(), event.getEffectInstance());
    }

    @SubscribeEvent
    public static void onExpired(MobEffectEvent.Expired event) {
        woken(event.getEntity(), event.getEffectInstance());
    }

    private static void woken(LivingEntity e, @Nullable MobEffectInstance what) {
        if (e.level().isClientSide() || !MIRRORED.contains(e.getUUID()) || !concerns(what)) return;
        SignaturePowers.later(0, () -> {                                                                      // Tensura's deeper sleeps come back one level lighter
            boolean lotm = e.hasEffect(ModEffects.ASLEEP), tensura = e.hasEffect(sleep()) || concerns(e.getEffect(drowsiness()));
            if (lotm && tensura) return;
            MIRRORED.remove(e.getUUID());
            if (lotm) e.removeEffect(ModEffects.ASLEEP);
            if (e.hasEffect(sleep())) e.removeEffect(sleep());
        });
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        STAGE.clear();
        SERVES.clear();
        CAST.clear();
        MIRRORED.clear();
    }
}
