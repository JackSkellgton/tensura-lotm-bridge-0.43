package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.MarionetteUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What the Fog of History holds for ten minutes: every block that was destroyed, and every ally who fell. It is only written down while a
 * Lord of Mysteries is in the world, for only they can call it back (the Fog of History, the wishes).
 * What somebody dug out with their own hands is not destroyed, and neither ores nor blocks of treasure come back: nothing is gained by it.
 */
public final class History {
    private History() {}

    private static final int LASTS = 20 * 600, MOST = 60_000, MOST_FALLEN = 64;

    /** A block that was, and since when it is gone (or, in ORIGIN, changed). */
    private record Was(BlockState state, long at) {}

    private record Fallen(UUID id, UUID master, Component name, CompoundTag tag, long at, List<ItemStack> dropped) {}

    private static final Map<ResourceKey<Level>, LinkedHashMap<Long, Was>> LOST = new HashMap<>();
    /** What stood where something else was put by no player's hand: a barrier of ice for a minute is not what history remembers there. */
    private static final Map<ResourceKey<Level>, LinkedHashMap<Long, Was>> ORIGIN = new HashMap<>();
    private static final Set<Long> MINED = new HashSet<>();
    private static final List<Fallen> FALLEN = new ArrayList<>();
    private static final Map<UUID, Long> FALLEN_PLAYERS = new LinkedHashMap<>();
    private static volatile boolean watching;
    private static boolean restoring;

    public static boolean watching() {
        return watching;
    }

    /** Is there anybody to write it down for? */
    public static void watch(MinecraftServer server) {
        watching = BridgeConfig.HISTORY_REMEMBERS.get() && server.getPlayerList().getPlayers().stream().anyMatch(LordOfMysteries::isLord);
        if (!watching) {
            LOST.clear();
            ORIGIN.clear();
        }
    }

    // ---- blocks -----------------------------------------------------------------------------------------------------------------------
    private static boolean nothing(BlockState s) {
        return s.isAir() || s.getBlock() instanceof LiquidBlock || s.getBlock() instanceof BaseFireBlock;
    }

    private static boolean worthless(BlockState s) {
        Block b = s.getBlock();
        if (s.is(Tags.Blocks.ORES) || s.is(Tags.Blocks.STORAGE_BLOCKS) || b instanceof TntBlock) return false;
        return !s.hasBlockEntity() || b instanceof ChestBlock || b instanceof BarrelBlock || b instanceof AbstractFurnaceBlock || b instanceof SignBlock || b instanceof BedBlock;
    }

    /** From LostBlocksMixin: the block here is about to become another. */
    public static void changing(ServerLevel level, BlockPos at, BlockState to, int flags) {
        if (restoring || (flags & Block.UPDATE_MOVE_BY_PISTON) != 0 || !level.getServer().isSameThread() || !level.isLoaded(at)) return;
        BlockState from = level.getBlockState(at);
        if (from.getBlock() == to.getBlock()) return;
        boolean gone = nothing(to);
        if (gone && nothing(from)) return;
        long pos = at.asLong(), now = SignaturePowers.now();
        LinkedHashMap<Long, Was> origin = ORIGIN.computeIfAbsent(level.dimension(), k -> new LinkedHashMap<>());
        if (!gone) {
            Was first = origin.get(pos);
            if (first == null || first.at < now - LASTS) origin.put(pos, new Was(from, now));
            trim(origin, now);
            return;
        }
        Was first = origin.remove(pos);
        BlockState was = first != null && first.at >= now - LASTS ? first.state : from;
        if (nothing(was) || !worthless(was) || MINED.contains(pos)) return;
        if (from.getBlock() instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(at.below()))) return;      // it only fell
        LinkedHashMap<Long, Was> lost = LOST.computeIfAbsent(level.dimension(), k -> new LinkedHashMap<>());
        lost.remove(pos);
        lost.put(pos, new Was(was, now));
        trim(lost, now);
    }

    private static void trim(LinkedHashMap<Long, Was> all, long now) {
        Iterator<Was> eldest = all.values().iterator();
        while (eldest.hasNext() && (eldest.next().at < now - LASTS || all.size() > MOST)) eldest.remove();
    }

    private static List<Map.Entry<BlockPos, BlockState>> gone(ServerLevel level, Vec3 middle, double radius) {
        List<Map.Entry<BlockPos, BlockState>> out = new ArrayList<>();
        LinkedHashMap<Long, Was> lost = LOST.get(level.dimension());
        if (lost == null) return out;
        long now = SignaturePowers.now();
        for (Map.Entry<Long, Was> one : lost.entrySet()) {
            BlockPos at = BlockPos.of(one.getKey());
            if (one.getValue().at >= now - LASTS && at.getCenter().distanceToSqr(middle) <= radius * radius && level.isLoaded(at) && level.getBlockState(at).canBeReplaced()) {
                out.add(Map.entry(at, one.getValue().state));
            }
        }
        return out;
    }

    public static int lostNear(ServerLevel level, Vec3 middle, double radius) {
        return gone(level, middle, radius).size();
    }

    /** Puts back what was destroyed around here, from the ground up, within two seconds. @return how many blocks */
    public static int rebuild(ServerLevel level, Vec3 middle, double radius) {
        List<Map.Entry<BlockPos, BlockState>> back = gone(level, middle, radius);
        if (back.isEmpty()) return 0;
        back.sort(Comparator.comparingInt(e -> e.getKey().getY()));
        LinkedHashMap<Long, Was> lost = LOST.get(level.dimension());
        back.forEach(e -> lost.remove(e.getKey().asLong()));
        int each = Math.max(40, back.size() / 40 + 1), tick = 1;
        for (int i = 0; i < back.size(); i += each) {
            List<Map.Entry<BlockPos, BlockState>> some = back.subList(i, Math.min(back.size(), i + each));
            SignaturePowers.later(tick++, () -> put(level, some));
        }
        Map<Item, Integer> rubble = new HashMap<>();                          // what fell out of them goes back into them
        for (Map.Entry<BlockPos, BlockState> e : back) rubble.merge(e.getValue().getBlock().asItem(), 1, Integer::sum);
        rubble.remove(Items.AIR);
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(middle, radius * 2 + 8, radius * 2 + 8, radius * 2 + 8))) {
            int n = rubble.getOrDefault(item.getItem().getItem(), 0);
            if (n <= 0) continue;
            int taken = Math.min(n, item.getItem().getCount());
            rubble.put(item.getItem().getItem(), n - taken);
            ItemStack rest = item.getItem().copyWithCount(item.getItem().getCount() - taken);
            if (rest.isEmpty()) item.discard();
            else item.setItem(rest);
        }
        return back.size();
    }

    private static void put(ServerLevel level, List<Map.Entry<BlockPos, BlockState>> some) {
        restoring = true;
        try {
            int shown = 0;
            for (Map.Entry<BlockPos, BlockState> e : some) {
                BlockPos at = e.getKey();
                if (!level.isLoaded(at) || !level.getBlockState(at).canBeReplaced()) continue;
                level.setBlock(at, e.getValue(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                if (shown++ % 6 == 0) level.sendParticles(ParticleTypes.END_ROD, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 1, 0.4, 0.4, 0.4, 0.02);
            }
        } finally {
            restoring = false;
        }
        BlockPos near = some.getFirst().getKey();
        level.playSound(null, near, SoundEvents.AMETHYST_BLOCK_PLACE, SoundSource.PLAYERS, 1.2f, 0.7f);
        AABB box = new AABB(near).inflate(0.5);
        for (Map.Entry<BlockPos, BlockState> e : some) box = box.minmax(new AABB(e.getKey()));
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box.inflate(1))) {                             // nobody is walled in
            if (e.isSpectator() || e.noPhysics) continue;
            double y = e.getY();
            for (int up = 0; up < 40 && !level.noCollision(e, e.getBoundingBox().move(0, y - e.getY(), 0)); up++) y = Math.floor(y) + 1;
            if (y != e.getY()) e.teleportTo(e.getX(), y, e.getZ());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onMined(BlockEvent.BreakEvent event) {
        if (watching && !event.isCanceled()) MINED.add(event.getPos().asLong());
    }

    /** What a player puts down belongs there. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlaced(BlockEvent.EntityPlaceEvent event) {
        if (!watching || event.isCanceled() || !(event.getEntity() instanceof ServerPlayer p)) return;
        LinkedHashMap<Long, Was> origin = ORIGIN.get(p.level().dimension());
        if (origin != null) origin.remove(event.getPos().asLong());
    }

    // ---- allies -----------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (!watching || event.isCanceled() || !(e.level() instanceof ServerLevel)) return;
        if (e instanceof ServerPlayer p) {
            FALLEN_PLAYERS.put(p.getUUID(), SignaturePowers.now());
            return;
        }
        UUID master = e instanceof Mob ? Allegiance.master(e) : null;
        if (master == null || SignaturePowers.risenFor(e) != null || e.getType() == EntityType.ENDER_DRAGON || !e.getType().canSerialize()) return;
        try {
            CompoundTag tag = new CompoundTag();
            tag.putString("id", EntityType.getKey(e.getType()).toString());
            e.saveWithoutId(tag);
            FALLEN.removeIf(f -> f.id.equals(e.getUUID()));
            FALLEN.add(new Fallen(e.getUUID(), master, e.getName().copy(), tag, SignaturePowers.now(), new ArrayList<>()));
            if (FALLEN.size() > MOST_FALLEN) FALLEN.removeFirst();
        } catch (RuntimeException ex) {
            TensuraLotm.LOGGER.warn("History could not take in {}", e.getType(), ex);
        }
    }

    /** What an ally left behind they do not bring back a second time. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDrops(LivingDropsEvent event) {
        for (Fallen f : FALLEN) if (f.id.equals(event.getEntity().getUUID())) event.getDrops().forEach(i -> f.dropped.add(i.getItem().copy()));
    }

    private static List<Fallen> mournedBy(ServerPlayer lord) {
        long now = SignaturePowers.now();
        FALLEN.removeIf(f -> f.at < now - LASTS);
        List<Fallen> out = new ArrayList<>(FALLEN.stream().filter(f -> f.master.equals(lord.getUUID())
                || lord.server.getPlayerList().getPlayer(f.master) instanceof ServerPlayer m && Allegiance.sameSide(m, lord)).toList());
        out.sort(Comparator.comparingLong((Fallen f) -> f.at).reversed());
        return out;
    }

    private static List<ServerPlayer> lostPlayers(ServerPlayer lord) {
        long now = SignaturePowers.now();
        FALLEN_PLAYERS.values().removeIf(at -> at < now - LASTS);
        return FALLEN_PLAYERS.keySet().stream().map(lord.server.getPlayerList()::getPlayer).filter(p -> p != null && p != lord && Allegiance.sameSide(p, lord)).toList();
    }

    /** The names of those who could be brought back. */
    public static List<Component> fallen(ServerPlayer lord) {
        List<Component> out = new ArrayList<>();
        lostPlayers(lord).forEach(p -> out.add(p.getName()));
        mournedBy(lord).forEach(f -> out.add(f.name));
        return out;
    }

    /** Brings back the last who fell. @return their names */
    public static List<Component> bringBack(ServerPlayer lord, int most) {
        List<Component> out = new ArrayList<>();
        ServerLevel level = lord.serverLevel();
        for (ServerPlayer p : lostPlayers(lord)) {
            if (out.size() >= most) return out;
            FALLEN_PLAYERS.remove(p.getUUID());
            ServerPlayer back = p;
            if (p.isDeadOrDying()) {
                back = p.server.getPlayerList().respawn(p, false, Entity.RemovalReason.KILLED);
                p.connection.player = back;
            }
            Vec3 at = beside(lord, out.size(), back);
            back.teleportTo(level, at.x, at.y, at.z, lord.getYRot() + 180, 0);
            back.setHealth(back.getMaxHealth());
            returned(level, back);
            out.add(back.getName());
        }
        for (Fallen f : mournedBy(lord)) {
            if (out.size() >= most) return out;
            Mob back = create(level, f);
            FALLEN.remove(f);
            if (back == null) continue;
            Vec3 at = beside(lord, out.size(), back);
            back.moveTo(at.x, at.y, at.z, lord.getYRot() + 180, 0);
            if (level.getEntity(back.getUUID()) instanceof Entity body) body.discard();
            if (!level.addFreshEntity(back)) continue;
            back.setHealth(back.getMaxHealth());
            if (MarionetteUtils.isMarionette(back) && lord.server.getPlayerList().getPlayer(f.master) instanceof ServerPlayer m) {
                m.getData(ModAttachments.MARIONETTE_OWNER_COMPONENT).addMarionette(back.getUUID());
            }
            returned(level, back);
            out.add(back.getName());
        }
        return out;
    }

    private static Mob create(ServerLevel level, Fallen f) {
        CompoundTag tag = f.tag.copy();
        for (String gone : List.of("DeathTime", "HurtTime", "HurtByTimestamp", "Fire", "Motion", "active_effects", "leash", "Passengers")) tag.remove(gone);
        tag.putFloat("Health", 1);
        if (!f.dropped.isEmpty()) tag.remove("Items");
        if (!(EntityType.create(tag, level).orElse(null) instanceof Mob m)) return null;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack worn = m.getItemBySlot(slot);
            if (!worn.isEmpty() && f.dropped.stream().anyMatch(d -> ItemStack.isSameItem(d, worn))) m.setItemSlot(slot, ItemStack.EMPTY);
        }
        return m;
    }

    private static Vec3 beside(ServerPlayer lord, int i, Entity who) {
        for (int k = 0; k < 12; k++) {
            double turn = Math.toRadians(-lord.getYRot()) + (i + k) * 0.7 * ((i + k) % 2 == 0 ? 1 : -1), far = 3 + i * 0.15;
            Vec3 at = lord.position().add(Math.sin(turn) * far, 0.1, Math.cos(turn) * far);
            if (lord.level().noCollision(who.getDimensions(who.getPose()).makeBoundingBox(at))) return at;
        }
        return lord.position();
    }

    private static void returned(ServerLevel level, LivingEntity e) {
        com.mcslop.tensuralotm.link.PowerLooks.mist(e);
        level.playSound(null, e.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 2, 0.8f);
    }

    // ---- time -------------------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!MINED.isEmpty()) MINED.clear();
        if (SignaturePowers.now() % 20 == 0) watch(event.getServer());
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        LOST.clear();
        ORIGIN.clear();
        MINED.clear();
        FALLEN.clear();
        FALLEN_PLAYERS.clear();
        watching = false;
    }
}
