package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.mixin.ShadowCageAccess;
import com.mcslop.tensuralotm.mixin.TimeFieldAccess;
import com.mcslop.tensuralotm.skill.SkillFx;
import de.jakob.lotm.beyonders.abilities.error.handler.TimeHandler;
import de.jakob.lotm.beyonders.abilities.justiciar.ImprisonAbility;
import de.jakob.lotm.entity.custom.ability_entities.hanged_man_pathway.ShadowCageEntity;
import de.jakob.lotm.util.helper.AbilityUtil;
import io.github.manasmods.tensura.entity.magic.barrier.BarrierEntity;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Two things only a Fool of Sequence 0 takes in: history, which then says it was a projection that was struck or caged, and time, which forgets to stop for them. */
public final class FoolTales {
    private FoolTales() {}

    private static final int SECOND = 20;
    public static final int LASTS = 15 * SECOND, REST = 45 * SECOND;
    /** A weak enemy's blow uses up one telling, a strong one's or a prison two. */
    public static final int TELLINGS = 4;
    private static final ResourceLocation LABYRINTH = ResourceLocation.fromNamespaceAndPath("lotmcraft", "space_time_labyrinth");
    private static final int WALL_REACH = 32, CLEAR_OF_SHADOWS = 19;

    private static final class Tale {
        private final long until;
        private int left = TELLINGS;
        private long same;

        private Tale(long until) {
            this.until = until;
        }
    }

    private static final Map<UUID, Tale> TOLD = new HashMap<>();
    private static final Map<UUID, Long> TIMELESS = new HashMap<>(), HISTORY_AGAIN = new HashMap<>(), TIME_AGAIN = new HashMap<>();

    private static long now() {
        return SignaturePowers.now();
    }

    private static void say(LivingEntity to, String key, Object... args) {
        AbilityUtil.sendActionBar(to, Component.translatable("tensuralotm.fooling." + key, args).withColor(SkillFx.color("fool")));
    }

    private static boolean rests(Map<UUID, Long> again, ServerPlayer p) {
        long left = again.getOrDefault(p.getUUID(), 0L) - now();
        if (left <= 0 || left > REST) return false;                                          // longer than it could be: another world, another clock
        say(p, "again", Mth.ceil(left / (float) SECOND));
        return true;
    }

    // ---- Fool History --------------------------------------------------------------------------------------------------------------------
    /** @return whether history was fooled; it does not fall for it again at once */
    public static boolean history(ServerPlayer p) {
        if (rests(HISTORY_AGAIN, p)) return false;
        HISTORY_AGAIN.put(p.getUUID(), now() + REST);
        Tale t = new Tale(now() + LASTS);
        TOLD.put(p.getUUID(), t);
        PowerLooks.on(p, PowerLooks.Kind.TALES, LASTS, t.left);
        p.serverLevel().playSound(null, p.blockPosition(), ModSounds.FOOL_HISTORY.get(), SoundSource.PLAYERS, 1.5f, 1);
        say(p, "history.done", t.left);
        free(p, t);                                                                          // whoever is caged already never was
        return true;
    }

    @Nullable
    private static Tale tale(LivingEntity e) {
        Tale t = TOLD.isEmpty() ? null : TOLD.get(e.getUUID());
        return t != null && t.left > 0 && t.until >= now() ? t : null;
    }

    /** How many more blows or prisons history will deny. */
    public static int tellings(LivingEntity e) {
        Tale t = tale(e);
        return t == null ? 0 : t.left;
    }

    private static void told(ServerPlayer p, Tale t, int cost, String key) {
        t.left = Math.max(0, t.left - cost);
        ServerLevel level = p.serverLevel();
        PowerLooks.on(p, PowerLooks.Kind.TALES, t.left == 0 ? 0 : (int) (t.until - now()), Math.max(1, t.left));
        level.playSound(null, p.blockPosition(), ModSounds.FOOL_HISTORY.get(), SoundSource.PLAYERS, 1, 1.35f);
        if (t.left == 0) {
            TOLD.remove(p.getUUID());
            say(p, "history.over");
        } else say(p, key, t.left);
    }

    /** Last of all: what others have turned aside already is not worth a lie. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onHit(LivingIncomingDamageEvent event) {
        if (TOLD.isEmpty() || !(event.getEntity() instanceof ServerPlayer p) || !(event.getSource().getEntity() instanceof LivingEntity by) || by == p) return;
        Tale t = tale(p);
        if (t == null || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) || p.isCreative()) return;
        if (event.getAmount() < p.getMaxHealth() * 0.02f) return;                            // nothing history would have written down
        event.setCanceled(true);
        if (now() < t.same) return;                                                          // a volley is one blow
        t.same = now() + SECOND / 2;
        if (!FoolStage.hasFalseSelf(p)) {
            Vec3 way = by.position().subtract(p.position()).multiply(1, 0, 1);
            Vec3 at = way.lengthSqr() < 0.01 ? p.position() : p.position().add(way.normalize().scale(Math.min(1.3, way.length() / 2)));
            if (!p.serverLevel().noCollision(p, p.getBoundingBox().move(at.subtract(p.position())))) at = p.position();
            FoolStage.falseSelf(p, at, 4 * SECOND);
        }
        told(p, t, PathwayCounters.isTensuraBoss(by) || PowerLadder.rank(by) >= PowerLadder.rank(p) ? 2 : 1, "history.blow");
    }

    /** The door into the labyrinth opened for somebody; it was not you who was drawn in. */
    @SubscribeEvent
    public static void onTravel(EntityTravelToDimensionEvent event) {
        if (TOLD.isEmpty() || !event.getDimension().location().equals(LABYRINTH) || !(event.getEntity() instanceof ServerPlayer p)) return;
        Tale t = tale(p);
        if (t == null) return;
        event.setCanceled(true);
        told(p, t, 2, "history.prison");
    }

    /** Out of whatever holds this player, a projection left in their place. */
    private static void free(ServerPlayer p, Tale t) {
        if (!p.isAlive() || p.isSpectator() || p.isCreative()) return;
        ServerLevel level = p.serverLevel();
        var imprisoned = TensuraMobEffects.getReference(TensuraMobEffects.INFINITE_IMPRISONMENT);
        List<BarrierEntity> walls = level.getEntitiesOfClass(BarrierEntity.class, p.getBoundingBox(),
                b -> b.isAlive() && !b.canWalkThrough() && !b.canWalkThrough(p) && b.getBoundingBox().contains(p.position().add(0, 0.1, 0))
                        && b.getOwner() instanceof LivingEntity by && by != p && !Allegiance.sameSide(p, by));
        List<ShadowCageEntity> shadows = level.getEntitiesOfClass(ShadowCageEntity.class, p.getBoundingBox().inflate(16),
                c -> c.position().distanceTo(p.position()) < 15 && !p.getUUID().equals(((ShadowCageAccess) c).tensuralotm$owner()));
        boolean shut = walled(level, p), prison = shut || !walls.isEmpty() || !shadows.isEmpty() || p.hasEffect(imprisoned) || ImprisonAbility.IMPRISONED.contains(p.getUUID());
        if (!prison && !FoolStage.held(p)) return;
        Vec3 from = p.position(), to = outside(level, p, shut, walls, shadows);
        p.removeEffect(imprisoned);
        p.removeEffect(TensuraMobEffects.getReference(TensuraMobEffects.SPATIAL_BLOCKADE));
        ImprisonAbility.releaseTarget(p.getUUID());
        FoolStage.soften(p);
        if (to != null) {
            p.teleportTo(to.x, to.y, to.z);
            p.resetFallDistance();
            PowerLooks.mist(level, to.add(0, 1, 0), 1.1);
            FoolStage.falseSelf(p, from, 6 * SECOND);
        }
        told(p, t, prison ? 2 : 1, "history.prison");
    }

    private static boolean barrier(ServerLevel level, Vec3 at) {
        return level.getBlockState(BlockPos.containing(at)).is(Blocks.BARRIER);
    }

    /** How far off the last invisible wall this way is, or 0. */
    private static double wall(ServerLevel level, Vec3 from, Vec3 way) {
        double last = 0;
        for (double d = 0.5; d <= WALL_REACH; d += 0.5) {
            Vec3 at = from.add(way.scale(d));
            if (!level.isLoaded(BlockPos.containing(at))) break;
            if (barrier(level, at.add(0, 0.5, 0)) || barrier(level, at.add(0, 1.5, 0))) last = d;
            else if (last > 0 && d > last + 4) break;
        }
        return last;
    }

    /** Invisible walls on every side: LOTMCraft's cages are made of them. */
    private static boolean walled(ServerLevel level, ServerPlayer p) {
        for (int i = 0; i < 8; i++) if (wall(level, p.position(), new Vec3(Mth.cos(i * Mth.PI / 4), 0, Mth.sin(i * Mth.PI / 4))) == 0) return false;
        return true;
    }

    /** The nearest place to stand that is in none of it, rather where you look. */
    @Nullable
    private static Vec3 outside(ServerLevel level, ServerPlayer p, boolean shut, List<BarrierEntity> walls, List<ShadowCageEntity> shadows) {
        Vec3 from = p.position();
        float look = (p.getYRot() + 90) * Mth.DEG_TO_RAD;
        List<AABB> boxes = new ArrayList<>(walls.stream().map(b -> b.getBoundingBox().inflate(1)).toList());
        for (int i = 0; i < 16; i++) {
            float angle = look + (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * Mth.TWO_PI / 16;
            Vec3 way = new Vec3(Mth.cos(angle), 0, Mth.sin(angle));
            double least = Math.max(4, shut ? wall(level, from, way) + 2.5 : 0);
            for (double d = least; d < least + WALL_REACH + 16; d += 1.5) {
                Vec3 at = from.add(way.scale(d));
                if (!level.isLoaded(BlockPos.containing(at))) break;
                if (boxes.stream().anyMatch(b -> b.contains(at)) || shadows.stream().anyMatch(c -> c.position().distanceTo(at) < CLEAR_OF_SHADOWS)) continue;
                Vec3 ground = ground(level, p, at);
                if (ground != null) return ground;
            }
        }
        return null;
    }

    @Nullable
    private static Vec3 ground(ServerLevel level, ServerPlayer p, Vec3 at) {
        BlockPos spot = BlockPos.containing(at);
        for (int i = 0; i < 14; i++) {
            BlockPos b = spot.above(i % 2 == 0 ? -i / 2 : (i + 1) / 2);
            var below = level.getBlockState(b.below());
            if (!below.blocksMotion() || below.is(Blocks.BARRIER)) continue;
            Vec3 feet = Vec3.atBottomCenterOf(b);
            AABB box = p.getBoundingBox().move(feet.subtract(p.position()));
            if (level.noCollision(p, box) && !level.containsAnyLiquid(box)) return feet;
        }
        return null;
    }

    // ---- Fool Time -----------------------------------------------------------------------------------------------------------------------
    public static boolean time(ServerPlayer p) {
        if (rests(TIME_AGAIN, p)) return false;
        TIME_AGAIN.put(p.getUUID(), now() + REST);
        TIMELESS.put(p.getUUID(), now() + LASTS);
        runOn();
        giveBack(p);
        PowerLooks.on(p, PowerLooks.Kind.AFTERIMAGES, LASTS, 1);
        p.serverLevel().playSound(null, p.blockPosition(), ModSounds.FOOL_TIME.get(), SoundSource.PLAYERS, 1.5f, 1);
        say(p, "time.done");
        return true;
    }

    /** Does time go on for this one, whatever was done to it? Asked by everything that stops, slows or turns it back. */
    public static boolean outOfTime(Entity e) {
        if (TIMELESS.isEmpty() || !(e instanceof ServerPlayer)) return false;
        Long until = TIMELESS.get(e.getUUID());
        return until != null && until >= now();
    }

    /** A field of changed time has just counted whom it holds. */
    public static void runOn() {
        if (TIMELESS.isEmpty()) return;
        long now = now();
        TIMELESS.forEach((id, until) -> {
            if (until < now) return;
            TimeFieldAccess.tensuralotm$held().remove(id);
            TimeFieldAccess.tensuralotm$saved().remove(id);
            TimeFieldAccess.tensuralotm$entered().remove(id);
        });
    }

    /** Stolen time is theirs again. */
    private static void giveBack(ServerPlayer p) {
        if (TimeHandler.isTimeStolen(p)) TimeHandler.giftTime(p, 0);
    }

    // ---- events --------------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        long now = now();
        if (now % 5 != 0) return;
        if (!TOLD.isEmpty()) {
            TOLD.values().removeIf(t -> t.until < now || t.left <= 0);
            for (UUID id : List.copyOf(TOLD.keySet())) {
                ServerPlayer p = event.getServer().getPlayerList().getPlayer(id);
                Tale t = TOLD.get(id);
                if (p != null && t != null) free(p, t);
            }
        }
        if (!TIMELESS.isEmpty()) {
            TIMELESS.values().removeIf(until -> until < now);
            for (UUID id : TIMELESS.keySet()) {
                ServerPlayer p = event.getServer().getPlayerList().getPlayer(id);
                if (p != null) giveBack(p);
            }
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        TOLD.remove(p.getUUID());
        TIMELESS.remove(p.getUUID());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        TOLD.clear();
        TIMELESS.clear();
        HISTORY_AGAIN.clear();
        TIME_AGAIN.clear();
    }
}
