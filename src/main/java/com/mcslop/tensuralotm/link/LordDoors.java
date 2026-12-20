package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.skill.LordOfMysteriesSkill;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.util.helper.AbilityUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Doors upon Doors: the Lord shuts their enemies in a ring of standing doors. Whoever leaves, on foot or through space, has gone through one of
 * them. Most lead back in on the other side; one in three is the wrong one and throws them out of the world. A boss is never lost that way:
 * every door costs it a little of its life, and after a few seconds it has seen through the maze.
 */
public final class LordDoors {
    private LordDoors() {}

    public static final double RADIUS = 8;
    public static final int TICKS = 600, BOSS_TICKS = 150;
    /** One door in so many is the wrong one. */
    public static int wrong = 3;

    private static final class Maze {
        private final ServerLevel level;
        private final Vec3 middle;
        private final UUID lord;
        private final long since = SignaturePowers.now();
        /** Who is in it, and until when it can hold them. */
        private final Map<UUID, Long> inside = new HashMap<>();
        private final Map<UUID, Vec3> last = new HashMap<>();

        private Maze(ServerLevel level, Vec3 middle, UUID lord) {
            this.level = level;
            this.middle = middle;
            this.lord = lord;
        }
    }

    private static final Map<UUID, Maze> MAZES = new HashMap<>();

    /** @return how many are shut in */
    public static int open(ServerPlayer p, Vec3 middle) {
        Maze m = new Maze(p.serverLevel(), middle, p.getUUID());
        Maze old = MAZES.put(p.getUUID(), m);
        if (old != null) PowerLooks.at(old.level, old.middle, PowerLooks.Kind.DOORS, 0, 0, RADIUS);
        gather(p, m);
        show(m);
        m.level.playSound(null, middle.x, middle.y, middle.z, ModSounds.DOORS_RISE.get(), SoundSource.PLAYERS, 3, 1);
        return m.inside.size();
    }

    private static void show(Maze m) {
        int age = (int) (SignaturePowers.now() - m.since);
        PowerLooks.at(m.level, m.middle, PowerLooks.Kind.DOORS, TICKS - age, age, RADIUS);
    }

    private static boolean within(Maze m, Vec3 at) {
        return at.subtract(m.middle).horizontalDistance() <= RADIUS && Math.abs(at.y - m.middle.y) < 24;
    }

    /** Whoever wandered in does not wander out. */
    private static void gather(ServerPlayer lord, Maze m) {
        for (LivingEntity f : UniquenessSkill.foes(lord, 160)) {
            if (within(m, f.position())) m.inside.putIfAbsent(f.getUUID(), LordOfMysteriesSkill.isBoss(f) ? SignaturePowers.now() + BOSS_TICKS : Long.MAX_VALUE);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (MAZES.isEmpty()) return;
        long now = SignaturePowers.now();
        MAZES.values().removeIf(m -> now - m.since >= TICKS || event.getServer().getPlayerList().getPlayer(m.lord) == null);
        for (Maze m : List.copyOf(MAZES.values())) {
            ServerPlayer lord = event.getServer().getPlayerList().getPlayer(m.lord);
            if (lord.level() == m.level && now % 5 == 0) gather(lord, m);
            if ((now - m.since) % 40 == 0 && now > m.since) show(m);
            Set<UUID> done = new HashSet<>();
            for (Map.Entry<UUID, Long> one : List.copyOf(m.inside.entrySet())) {
                if (one.getValue() < now) continue;                           // it has seen through the doors
                Entity e = m.level.getEntity(one.getKey());
                if (e == null && event.getServer().getPlayerList().getPlayer(one.getKey()) instanceof ServerPlayer away && away.isAlive()) e = away;      // left for another world
                if (!(e instanceof LivingEntity f) || !f.isAlive()) {
                    if (e != null) done.add(one.getKey());
                    continue;
                }
                if (f.level() == m.level && within(m, f.position())) m.last.put(f.getUUID(), f.position());
                else if (through(lord, m, f)) done.add(one.getKey());
            }
            done.forEach(m.inside::remove);
            for (Projectile shot : new ArrayList<>(m.level.getEntitiesOfClass(Projectile.class, AABB.ofSize(m.middle, RADIUS * 2 + 8, 48, RADIUS * 2 + 8)))) {
                Entity by = shot.getOwner();
                if (by == null || !m.inside.containsKey(by.getUUID()) || within(m, shot.position()) || !within(m, new Vec3(shot.xo, shot.yo, shot.zo))) continue;
                Vec3 out = shot.position().subtract(m.middle).multiply(1, 0, 1).normalize();
                shot.setPos(m.middle.x - out.x * (RADIUS - 0.5), shot.getY(), m.middle.z - out.z * (RADIUS - 0.5));
            }
        }
    }

    /** @return whether the maze is rid of them */
    private static boolean through(ServerPlayer lord, Maze m, LivingEntity f) {
        Vec3 last = m.last.getOrDefault(f.getUUID(), m.middle), out = (f.level() == m.level ? f.position() : last).subtract(m.middle).multiply(1, 0, 1);
        out = out.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : out.normalize();
        boolean boss = LordOfMysteriesSkill.isBoss(f);
        Vec3 door = m.middle.add(out.scale(RADIUS));
        PowerLooks.mist(m.level, new Vec3(door.x, last.y + 1, door.z), 1.3);
        if (!boss && f.getRandom().nextInt(wrong) == 0) {
            m.level.playSound(null, door.x, last.y, door.z, ModSounds.WRONG_DOOR.get(), SoundSource.PLAYERS, 2, 1);
            if (f instanceof ServerPlayer p) {
                AbilityUtil.sendActionBar(p, Component.translatable("tensuralotm.lord_of_mysteries.wrong_door").withColor(0x5d6fd6));
                LordOfMysteriesSkill.castAway(p);
            } else LordOfMysteriesSkill.erase(f, lord, 1, 1e6f);
            return true;
        }
        Vec3 back = standing(m, f, m.middle.subtract(out.scale(RADIUS - 1.5)), last.y);
        f.teleportTo(m.level, back.x, back.y, back.z, Set.of(), f.getYRot(), f.getXRot());
        m.last.put(f.getUUID(), back);
        PowerLooks.mist(m.level, back.add(0, 1, 0), 1.3);
        m.level.playSound(null, back.x, back.y, back.z, ModSounds.DOOR_STEP.get(), SoundSource.PLAYERS, 1.5f, 0.9f + f.getRandom().nextFloat() * 0.2f);
        if (boss) {
            LordOfMysteriesSkill.erase(f, lord, 0.05f, 0);
            if (f instanceof net.minecraft.world.entity.Mob mob) MarionetteLink.clearTarget(mob);
        }
        return false;
    }

    private static Vec3 standing(Maze m, LivingEntity f, Vec3 at, double y) {
        for (int k = 0; k < 16; k++) {
            double high = Math.floor(y) + (k % 2 == 0 ? k / 2 : -(k + 1) / 2);
            Vec3 spot = new Vec3(at.x, high + 0.05, at.z);
            if (m.level.noCollision(f.getDimensions(f.getPose()).makeBoundingBox(spot)) && !m.level.getBlockState(BlockPos.containing(spot).below()).isAir()) return spot;
        }
        return m.middle.add(0, 0.1, 0);
    }

    /** For those who ask whether somebody is caught in one. */
    public static boolean holds(LivingEntity e) {
        return MAZES.values().stream().anyMatch(m -> m.inside.getOrDefault(e.getUUID(), 0L) >= SignaturePowers.now());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        MAZES.clear();
    }
}
