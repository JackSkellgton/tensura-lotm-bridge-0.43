package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.skill.SkillFx;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.ControllingUtils;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.AbilityUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the Black Emperor pathway was missing: an aura of entropy (Sequence 2), the Autocrat's law and the Return of the Emperor (0).
 * The entries of the ability menu are in {@link PathAbilities}. Entropy does not weaken powers, as the Pale World does: they fail,
 * more and more often. The law holds for enemies only; a boss obeys it for a quarter of the time and is never silenced.
 */
public final class EmperorPowers {
    private EmperorPowers() {}

    private static final int SECOND = 20;
    private static final String EMPEROR = "black_emperor";

    private static long now() {
        return SignaturePowers.now();
    }

    private static void say(LivingEntity to, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.emperor." + key, args).withColor(SkillFx.color(EMPEROR)));
    }

    @Nullable
    private static ServerPlayer player(ServerLevel level, UUID id) {
        return level.getServer().getPlayerList().getPlayer(id);
    }

    // ---- Sequence 2: entropy ------------------------------------------------------------------------------------------------------------------
    public static final double ENTROPY_RADIUS = 20;
    /** What a second near you adds to the chance that a power fails, and how fast that wears off elsewhere. */
    private static final float ROTS = 0.04f, MENDS = 0.1f;

    private static final class Decay {
        private final LivingEntity who;
        private float part;

        private Decay(LivingEntity who) {
            this.who = who;
        }
    }

    private static final Map<UUID, Long> AURAS = new HashMap<>();
    private static final Map<UUID, Decay> DECAY = new HashMap<>();

    /** It goes where you go. The longer they fight you, the more often their powers come to nothing. */
    public static void entropy(ServerPlayer p) {
        int ticks = (30 + 10 * Math.max(0, 2 - FoolStage.sequence(p))) * SECOND;
        AURAS.put(p.getUUID(), now() + ticks);
        PowerLooks.on(p, PowerLooks.Kind.ENTROPY, ticks, ENTROPY_RADIUS);
        p.serverLevel().playSound(null, p.blockPosition(), ModSounds.ENTROPY.get(), SoundSource.PLAYERS, 2, 1);
        say(p, "entropy");
    }

    /** The chance that a power of theirs fails, 0 to 1. */
    public static float decay(LivingEntity e) {
        Decay d = DECAY.isEmpty() ? null : DECAY.get(e.getUUID());
        return d == null ? 0 : d.part;
    }

    private static void rot() {
        Set<UUID> inside = new HashSet<>();
        for (UUID id : AURAS.keySet()) {
            ServerPlayer p = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer().getPlayerList().getPlayer(id);
            if (p == null || !p.isAlive()) continue;
            for (LivingEntity e : DeathPowers.foes(p, p.serverLevel(), p.position(), ENTROPY_RADIUS)) {
                inside.add(e.getUUID());
                Decay d = DECAY.computeIfAbsent(e.getUUID(), x -> new Decay(e));
                float most = FoolFates.boss(e) ? 0.25f : PowerLadder.rank(e) >= PowerLadder.rank(p) ? 0.4f : 0.8f;
                if (d.part == 0 && e instanceof Player) say(e, "entropy.yours");
                d.part = Math.max(d.part, Math.min(most, d.part + ROTS * (most >= 0.8f ? 1 : 0.5f)));
            }
        }
        DECAY.values().removeIf(d -> d.who.isRemoved() || !inside.contains(d.who.getUUID()) && (d.part -= MENDS) <= 0);
    }

    /** Asked before a skill of Tensura's goes off. */
    public static boolean decays(LivingEntity e) {
        float part = decay(e);
        if (part <= 0 || e.getRandom().nextFloat() >= part) return false;
        say(e, "entropy.fails");
        return true;
    }

    // ---- Sequence 0: the Autocrat -----------------------------------------------------------------------------------------------------------------
    public static final int FLY = 0, HEAL = 1, POWERS = 2;
    public static final double LAW_RADIUS = 32;
    private static final int LAW_TICKS = 30 * SECOND;
    private static final String[] LAWS = {"fly", "heal", "powers"};

    private record Law(ServerLevel level, Vec3 middle, int what, long since) {}

    private static final Map<UUID, Law> LAW = new HashMap<>();

    /** From now on only you may do this one thing here. A new law takes the place of the old one. */
    public static boolean law(ServerPlayer p, int what) {
        Law old = LAW.remove(p.getUUID());
        if (old != null) PowerLooks.at(old.level, old.middle, PowerLooks.Kind.LAW, 0, 0, LAW_RADIUS);
        Law l = new Law(p.serverLevel(), p.position(), what, now());
        LAW.put(p.getUUID(), l);
        PowerLooks.at(l.level, l.middle, PowerLooks.Kind.LAW, LAW_TICKS, 0, LAW_RADIUS);
        l.level.playSound(null, p.blockPosition(), ModSounds.LAW.get(), SoundSource.PLAYERS, 3, 1);
        for (ServerPlayer o : l.level.players()) if (o != p && forbids(what, o)) say(o, "law." + LAWS[what] + ".yours");
        say(p, "law." + LAWS[what]);
        enforce();
        return true;
    }

    /** Does somebody's law forbid this one to fly, to heal or to use powers, where they are? */
    public static boolean forbids(int what, LivingEntity e) {
        if (LAW.isEmpty() || !(e.level() instanceof ServerLevel level)) return false;
        for (var one : LAW.entrySet()) {
            Law l = one.getValue();
            if (l.what != what || l.level != level || l.middle.distanceToSqr(e.position()) > LAW_RADIUS * LAW_RADIUS) continue;
            ServerPlayer p = player(level, one.getKey());
            if (p == null || p == e || Allegiance.sameSide(p, e) || e instanceof Player o && (o.isSpectator() || o.isCreative() || !p.canHarmPlayer(o))) continue;
            if (now() - l.since <= DeathPowers.lasts(e, p, LAW_TICKS)) return true;
        }
        return false;
    }

    /** Asked before a skill of Tensura's goes off. */
    static boolean outlawed(LivingEntity e) {
        if (!forbids(POWERS, e)) return false;
        say(e, "law.powers.yours");
        return true;
    }

    private static void enforce() {
        for (var one : LAW.entrySet()) {
            Law l = one.getValue();
            ServerPlayer p = player(l.level, one.getKey());
            if (p == null || l.what == HEAL) continue;
            for (LivingEntity e : DeathPowers.foes(p, l.level, l.middle, LAW_RADIUS)) {
                if (!forbids(l.what, e)) continue;
                if (l.what == FLY) ground(e);
                else if (!FoolFates.boss(e) && now() % SECOND == 0) SignaturePowers.silence(p, e, e instanceof Player ? 50 : 25);
            }
        }
    }

    /** Whoever is in the air comes down. */
    private static void ground(LivingEntity e) {
        if (e.onGround() || e.isInWater()) return;
        if (e instanceof ServerPlayer p) {
            boolean flew = p.getAbilities().flying || p.isFallFlying();
            if (!flew) return;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.stopFallFlying();
            say(p, "law.fly.yours");
        } else if (!(e instanceof Mob m) || !(m.isNoGravity() || m.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.FlyingPathNavigation
                || m instanceof net.minecraft.world.entity.FlyingMob || m.getMoveControl() instanceof net.minecraft.world.entity.ai.control.FlyingMoveControl)) return;
        e.setDeltaMovement(e.getDeltaMovement().multiply(0.5, 0, 0.5).add(0, -0.7, 0));
        e.hurtMarked = true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHeal(LivingHealEvent event) {
        if (!LAW.isEmpty() && forbids(HEAL, event.getEntity())) event.setCanceled(true);
    }

    /** Creatures ask nobody before they use a power, so it is the harm that comes to nothing. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHit(LivingIncomingDamageEvent event) {
        if (LAW.isEmpty() && DECAY.isEmpty() || !(event.getEntity().level() instanceof ServerLevel level) || !(event.getSource().getEntity() instanceof LivingEntity by) || by == event.getEntity()) return;
        if (!DeathPowers.power(event.getSource(), by)) return;
        if (forbids(POWERS, by)) {
            if (FoolFates.boss(by)) event.setAmount(event.getAmount() * 0.5f);
            else event.setCanceled(true);
        } else if (decay(by) > 0 && by.getRandom().nextFloat() < decay(by)) event.setCanceled(true);
        if (event.isCanceled()) PowerLooks.mist(level, event.getEntity().getBoundingBox().getCenter(), 0.6);
    }

    // ---- Sequence 0: the Return of the Emperor -------------------------------------------------------------------------------------------------------
    private static final String RETURNED = "tensuralotm_returned";
    private static final long AGAIN = 60L * 60 * SECOND;

    /** How long until an Emperor may return once more, in ticks. */
    public static long rests(ServerPlayer p) {
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return kept.contains(RETURNED) ? Math.max(0, kept.getLong(RETURNED) + AGAIN - p.server.overworld().getGameTime()) : 0;
    }

    /** Other ways back go first, and Death's Endpoint still has the last word. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !BridgeConfig.EMPEROR_PATHWAY.get() || !BeyonderData.isBeyonder(p) || !EMPEROR.equals(BeyonderData.getPathway(p)) || BeyonderData.getSequence(p) != 0) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || ControllingUtils.isControlling(p) || rests(p) > 0) return;
        event.setCanceled(true);
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        kept.putLong(RETURNED, p.server.overworld().getGameTime());
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        p.setHealth(p.getMaxHealth() * 0.5f);
        for (MobEffectInstance i : List.copyOf(p.getActiveEffects())) if (i.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) p.removeEffect(i.getEffect());
        p.clearFire();
        p.resetFallDistance();
        p.addEffect(new MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 4 * SECOND, 4));
        for (LivingEntity e : DeathPowers.foes(p, p.serverLevel(), p.position(), 9)) {
            if (FoolFates.boss(e)) continue;
            Vec3 away = e.position().subtract(p.position()).multiply(1, 0, 1);
            e.setDeltaMovement((away.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : away.normalize()).scale(1.3).add(0, 0.4, 0));
            e.hurtMarked = true;
        }
        PowerLooks.on(p, PowerLooks.Kind.RETURN, 70, 1);
        p.serverLevel().playSound(null, p.blockPosition(), ModSounds.EMPEROR_RETURNS.get(), SoundSource.PLAYERS, 3, 1);
        say(p, "return");
    }

    // ---- time --------------------------------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        long now = now();
        if (!LAW.isEmpty()) {
            LAW.values().removeIf(l -> now - l.since > LAW_TICKS);
            if (now % 5 == 0) enforce();
            if (now % 40 == 0) for (Law l : LAW.values()) PowerLooks.at(l.level, l.middle, PowerLooks.Kind.LAW, (int) (LAW_TICKS - now + l.since), (int) Math.max(1, now - l.since), LAW_RADIUS);
        }
        if (now % SECOND != 0 || AURAS.isEmpty() && DECAY.isEmpty()) return;
        AURAS.values().removeIf(until -> until < now);
        rot();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        AURAS.clear();
        DECAY.clear();
        LAW.clear();
    }
}
