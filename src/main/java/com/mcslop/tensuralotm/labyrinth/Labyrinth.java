package com.mcslop.tensuralotm.labyrinth;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.artifact.SpiritMirrorItem;
import com.mcslop.tensuralotm.club.ClubJobs;
import com.mcslop.tensuralotm.link.ColossusReward;
import com.mcslop.tensuralotm.link.NpcScaling;
import com.mcslop.tensuralotm.lostcontrol.LostControlEntity;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.MarionetteUtils;
import de.jakob.lotm.beyonders.potions.PotionRecipe;
import de.jakob.lotm.beyonders.potions.PotionRecipeItemHandler;
import de.jakob.lotm.damage.ModDamageTypes;
import de.jakob.lotm.entity.ModEntities;
import de.jakob.lotm.entity.custom.BeyonderNPCEntity;
import de.jakob.lotm.util.BeyonderData;
import io.github.manasmods.tensura.storage.TensuraStorages;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The labyrinth behind the mist: four floors that are laid out anew each time, and what sleeps below them.
 * <ol>
 * <li>Catacombs: the dead, and walls that shoot.
 * <li>Hall of mirrors: glass, doors that lie, and yourself.
 * <li>Drowned archive: dark water, and whispers that fray the mind.
 * <li>Fallen church: four cultists whose ritual has to be stopped in time.
 * <li>The Sleeper: a Beyonder of any pathway who lost control.
 * </ol>
 * Everyone shares one labyrinth. A floor is built when the guardian above it falls. Whoever dies in it wakes at its entrance
 * with all they carry. Some days after the Sleeper's death the next visitor finds another one.
 */
public final class Labyrinth {
    private Labyrinth() {}

    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, TensuraLotm.id("labyrinth"));

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TensuraLotm.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TensuraLotm.MODID);
    public static final DeferredBlock<LabyrinthGate> GATE = BLOCKS.register("labyrinth_gate", () -> new LabyrinthGate(BlockBehaviour.Properties.of()
            .mapColor(MapColor.COLOR_LIGHT_GRAY).noCollission().noOcclusion().strength(-1f, 3600000f).noLootTable().lightLevel(s -> 9)
            .sound(SoundType.GLASS).pushReaction(PushReaction.BLOCK)));
    public static final DeferredItem<BlockItem> GATE_ITEM = ITEMS.registerSimpleBlockItem(GATE);

    /** On the player, kept through death: where they went in. */
    private static final String FROM = "tensuralotm_labyrinth_from";
    private static final int TICKS_PER_DAY = 24000, RITUAL_TICKS = 2400;

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        NeoForge.EVENT_BUS.register(Labyrinth.class);
    }

    // ---- what is kept -----------------------------------------------------------------------------------------------
    static final class State extends SavedData {
        /** 0: none yet. */
        int number;
        long seed;
        /** Floors that stand, and floors that should. */
        int built, opened;
        /** Rooms somebody has been in, a bit each. */
        final int[] visited = new int[LabyrinthPlan.FLOORS];
        final Set<UUID> guards = new HashSet<>();
        /** Time the Sleeper died, -1 while it lives; time the ritual is done, 0 for none. */
        long clearedAt = -1, ritualEnds;
        /** Of whoever entered it first: half of what lies in it is for them. */
        String pathway = "";
        private LabyrinthPlan plan;

        LabyrinthPlan plan() {
            if (plan == null || plan.seed != seed || plan.originX != number * 2048) plan = new LabyrinthPlan(seed, number);
            return plan;
        }

        static State load(CompoundTag tag, HolderLookup.Provider lookup) {
            State s = new State();
            s.number = tag.getInt("number");
            s.seed = tag.getLong("seed");
            s.built = tag.getInt("built");
            s.opened = tag.getInt("opened");
            int[] seen = tag.getIntArray("visited");
            System.arraycopy(seen, 0, s.visited, 0, Math.min(seen.length, s.visited.length));
            for (Tag t : tag.getList("guards", Tag.TAG_STRING)) s.guards.add(UUID.fromString(t.getAsString()));
            s.clearedAt = tag.getLong("cleared_at");
            s.ritualEnds = tag.getLong("ritual_ends");
            s.pathway = tag.getString("pathway");
            return s;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
            tag.putInt("number", number);
            tag.putLong("seed", seed);
            tag.putInt("built", built);
            tag.putInt("opened", opened);
            tag.putIntArray("visited", visited);
            ListTag list = new ListTag();
            guards.forEach(g -> list.add(StringTag.valueOf(g.toString())));
            tag.put("guards", list);
            tag.putLong("cleared_at", clearedAt);
            tag.putLong("ritual_ends", ritualEnds);
            tag.putString("pathway", pathway);
            return tag;
        }
    }

    @Nullable
    private static ServerLevel world(MinecraftServer server) {
        return server.getLevel(DIMENSION);
    }

    private static State state(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(State::new, State::load, null), "tensuralotm_labyrinth");
    }

    private record Waiting(ResourceKey<Level> level, Vec3 at) {}

    private record Later(long time, Runnable what) {}

    /** When each player last stood in the mist: it takes nobody twice who has not stepped out of it. */
    private static final Map<UUID, Integer> TOUCHED = new HashMap<>();
    private static final Map<UUID, Waiting> WAITING = new HashMap<>();
    private static final List<Later> LATER = new ArrayList<>();
    /** How far the floor being built has come. */
    private static int slice;

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent e) {
        TOUCHED.clear();
        WAITING.clear();
        LATER.clear();
        slice = 0;
    }

    // ---- in and out -------------------------------------------------------------------------------------------------
    /** Someone stands in the mist. */
    static void touch(ServerPlayer p) {
        int now = p.server.getTickCount();
        Integer last = TOUCHED.put(p.getUUID(), now);
        if (last != null && now - last < 20) return;
        if (p.level().dimension() != DIMENSION) {
            enter(p);
            return;
        }
        State s = state(p.serverLevel());
        int f = LabyrinthPlan.floorAt(p.getY()), room = s.plan().roomAt(p.getX(), p.getZ());
        if (f == 1 && f < s.built && room >= 0 && s.plan().floors[1].rooms()[room] == LabyrinthPlan.Kind.FALSE_DOOR) falseDoor(p, s, room);
        else leave(p);
    }

    public static void enter(ServerPlayer p) {
        ServerLevel level = world(p.server);
        if (!BridgeConfig.LABYRINTH.get() || level == null) {
            p.displayClientMessage(Component.translatable("tensuralotm.labyrinth.shut").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            return;
        }
        State s = state(level);
        if (s.number == 0 || s.clearedAt >= 0 && level.getGameTime() - s.clearedAt >= (long) BridgeConfig.LABYRINTH_REST_DAYS.get() * TICKS_PER_DAY) {
            renew(s, p.getRandom().nextLong(), pathwayOf(p));
        }
        if (s.built > 0) {
            goIn(p, level, s);
            return;
        }
        WAITING.put(p.getUUID(), new Waiting(p.level().dimension(), p.position()));
        p.displayClientMessage(Component.translatable("tensuralotm.labyrinth.forms").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
    }

    private static String pathwayOf(ServerPlayer p) {
        return BeyonderData.isBeyonder(p) ? BeyonderData.getPathway(p) : "";
    }

    /** A new one beside the last. Whoever is still in the old one can walk out of it. */
    private static void renew(State s, long seed, String pathway) {
        s.number++;
        s.seed = seed;
        s.built = 0;
        s.opened = 1;
        Arrays.fill(s.visited, 0);
        s.guards.clear();
        s.clearedAt = -1;
        s.ritualEnds = 0;
        s.pathway = pathway;
        s.setDirty();
        slice = 0;
    }

    private static void goIn(ServerPlayer p, ServerLevel level, State s) {
        if (p.level().dimension() != DIMENSION) {
            CompoundTag from = new CompoundTag(), data = p.getPersistentData(), kept = data.getCompound(Player.PERSISTED_NBT_TAG);
            from.putString("level", p.level().dimension().location().toString());
            from.putDouble("x", p.getX());
            from.putDouble("y", p.getY());
            from.putDouble("z", p.getZ());
            kept.put(FROM, from);
            data.put(Player.PERSISTED_NBT_TAG, kept);
        }
        int f = s.built - 1;
        put(p, level, s.plan().arrival(f));
        level.playSound(null, p.blockPosition(), SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.AMBIENT, 0.4f, 0.5f);
        first(s, f, f == LabyrinthPlan.HALL ? 1 : s.plan().floors[f].start());
        announce(p, f);
    }

    private static void put(ServerPlayer p, ServerLevel level, BlockPos at) {
        go(p, level, Vec3.atBottomCenterOf(at));
    }

    private static void go(ServerPlayer p, ServerLevel level, Vec3 at) {
        p.stopRiding();
        p.fallDistance = 0;
        p.teleportTo(level, at.x, at.y, at.z, p.getYRot(), p.getXRot());
        TOUCHED.put(p.getUUID(), p.server.getTickCount());
    }

    /** Back to where they went in. */
    public static void leave(ServerPlayer p) {
        CompoundTag kept = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (kept.contains(FROM)) {
            CompoundTag from = kept.getCompound(FROM);
            ResourceLocation id = ResourceLocation.tryParse(from.getString("level"));
            ServerLevel home = id == null ? null : p.server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
            if (home != null) {
                go(p, home, new Vec3(from.getDouble("x"), from.getDouble("y"), from.getDouble("z")));
                return;
            }
        }
        go(p, p.server.overworld(), Vec3.atBottomCenterOf(p.server.overworld().getSharedSpawnPos()));
    }

    private static void announce(ServerPlayer p, int f) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tensuralotm.labyrinth.floor." + (f + 1) + ".what").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("tensuralotm.labyrinth.floor." + (f + 1)).withStyle(ChatFormatting.WHITE)));
    }

    /** Dying in it is waking up outside. Whoever loses control or is killed outright stays dead. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlayerDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.level().dimension() != DIMENSION || !BridgeConfig.LABYRINTH_SPARES.get()) return;
        if (e.getSource().is(DamageTypes.GENERIC_KILL) || e.getSource().is(ModDamageTypes.LOOSING_CONTROL)) return;
        e.setCanceled(true);
        p.setHealth(p.getMaxHealth() * 0.5f);
        p.clearFire();
        p.invulnerableTime = 60;
        for (MobEffectInstance effect : List.copyOf(p.getActiveEffects())) {
            if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) p.removeEffect(effect.getEffect());
        }
        later(p.serverLevel(), 1, () -> {
            if (p.hasDisconnected() || p.level().dimension() != DIMENSION) return;
            leave(p);
            p.sendSystemMessage(Component.translatable("tensuralotm.labyrinth.woke").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            p.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.8f, 0.6f);
        });
    }

    private static void falseDoor(ServerPlayer p, State s, int from) {
        ServerLevel level = p.serverLevel();
        LabyrinthPlan.Kind[] rooms = s.plan().floors[1].rooms();
        int to = from;
        while (to == from || rooms[to] == LabyrinthPlan.Kind.EXIT) to = p.getRandom().nextInt(rooms.length);
        put(p, level, s.plan().at(1, to, 6, 1, 4));
        level.playSound(null, p.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.AMBIENT, 1f, 0.5f);
        p.displayClientMessage(Component.translatable("tensuralotm.labyrinth.lied").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        mirrored(level, p, LIFE[1], HARM[1]);
    }

    // ---- time passes ------------------------------------------------------------------------------------------------
    private static void later(ServerLevel level, int ticks, Runnable what) {
        LATER.add(new Later(level.getGameTime() + ticks, what));
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level) || level.dimension() != DIMENSION) return;
        long now = level.getGameTime();
        for (Later l : List.copyOf(LATER)) {
            if (l.time > now) continue;
            LATER.remove(l);
            l.what.run();
        }
        State s = state(level);
        if (s.built < s.opened) build(level, s);
        if (now % 20 == 0) {
            if (s.ritualEnds > 0) ritual(level, s, now);
            watchGuards(level, s);
        }
    }

    private static void build(ServerLevel level, State s) {
        LabyrinthPlan plan = s.plan();
        LabyrinthPlan.Sink out = (pos, block) -> level.setBlock(pos, block, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        int f = s.built, all = LabyrinthPlan.slices(f);
        for (int i = 0; i < 4 && slice < all; i++) plan.slice(f, slice++, out);
        if (slice < all) return;
        slice = 0;
        plan.furnish(f, out);
        if (f > 0) plan.openWayTo(f, out);
        if (f < LabyrinthPlan.MAZES) fillChests(level, s, f);
        s.built++;
        s.setDirty();
        if (f > 0) {
            BlockPos down = plan.ladder(f).above(LabyrinthPlan.GROUND[f - 1] - LabyrinthPlan.GROUND[f]);
            level.playSound(null, down, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 1.5f, 0.5f);
            level.sendParticles(ParticleTypes.SOUL, down.getX() + 0.5, down.getY() + 1, down.getZ() + 0.5, 40, 0.3, 0.6, 0.3, 0.03);
            tell(level, Component.translatable("tensuralotm.labyrinth.opens").withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
        }
        Map<UUID, Waiting> waiting = Map.copyOf(WAITING);
        WAITING.clear();
        waiting.forEach((id, w) -> {
            ServerPlayer p = level.getServer().getPlayerList().getPlayer(id);
            if (p != null && p.isAlive() && p.level().dimension() == w.level && p.position().distanceToSqr(w.at) < 64) goIn(p, level, s);
        });
    }

    private static void tell(ServerLevel level, Component text) {
        for (ServerPlayer p : level.players()) p.sendSystemMessage(text);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 10 != 0 || p.level().dimension() != DIMENSION || !p.isAlive() || p.isSpectator()) return;
        ServerLevel level = p.serverLevel();
        State s = state(level);
        LabyrinthPlan plan = s.plan();
        boolean here = p.getX() > plan.originX - 10 && p.getX() < plan.originX + 110 && p.getZ() > -30 && p.getZ() < 90;
        if (!here || s.built == 0) {
            if (p.getY() < 130) leave(p);                                      // fell out of an old one
            return;
        }
        if (p.getY() < LabyrinthPlan.GROUND[s.built - 1] - 3) {                // some powers lead through any wall
            put(p, level, plan.arrival(s.built - 1));
            return;
        }
        int f = LabyrinthPlan.floorAt(p.getY());
        if (f < 0 || f >= s.built) return;
        if (f == LabyrinthPlan.HALL) {
            if (!plan.inHall(p.getX(), p.getZ())) return;
            if (first(s, f, 1)) announce(p, f);
            if (p.blockPosition().distSqr(plan.bed()) < 13 * 13 && first(s, f, 0)) wake(level, s);
            return;
        }
        int room = plan.roomAt(p.getX(), p.getZ());
        if (room < 0) return;
        if (first(s, f, room)) visit(level, s, p, f, room, plan.floors[f].rooms()[room]);
        if (f == 2 && p.tickCount % 100 == 0) whisper(level, p);
    }

    /** Whether nobody was in this room before. */
    private static boolean first(State s, int f, int room) {
        if ((s.visited[f] & 1 << room) != 0) return false;
        s.visited[f] |= 1 << room;
        s.setDirty();
        return true;
    }

    // ---- the rooms --------------------------------------------------------------------------------------------------
    private static final String[][] DWELLERS = {
            {"minecraft:skeleton", "minecraft:zombie", "minecraft:skeleton", "lotmcraft:degenerate"}, {},
            {"minecraft:drowned", "minecraft:drowned", "lotmcraft:storm_remnant"},
            {"lotmcraft:degenerate", "lotmcraft:degenerated_beast"}};
    /** Their health and damage, as a share of the strength of whoever comes in. */
    private static final double[] LIFE = {0.6, 0.5, 0.9, 1.0}, HARM = {0.07, 0.07, 0.09, 0.11};

    private static void visit(ServerLevel level, State s, ServerPlayer p, int f, int room, LabyrinthPlan.Kind kind) {
        RandomSource r = level.random;
        switch (kind) {
            case START -> announce(p, f);
            case EXIT -> guard(level, s, p, f, room);
            case TRAP -> arrows(level, s, p, room);
            default -> {
                if (kind == LabyrinthPlan.Kind.PLAIN && r.nextInt(4) == 0) return;
                int n = 1 + r.nextInt(2) + (kind == LabyrinthPlan.Kind.TREASURE ? 1 : 0);
                for (int i = 0; i < n; i++) {
                    if (f == 1) mirrored(level, p, LIFE[1], HARM[1]);
                    else dweller(level, s, p, f, room, DWELLERS[f][r.nextInt(DWELLERS[f].length)], LIFE[f], HARM[f], 1);
                }
            }
        }
    }

    /** What a visitor is measured by: their body, or their blow if that is the mightier. */
    private static double strength(LivingEntity e) {
        double blow = e.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 0 : e.getAttributeValue(Attributes.ATTACK_DAMAGE);
        return Math.max(20, Math.max(e.getMaxHealth(), blow * 4)) * BridgeConfig.LABYRINTH_STRENGTH.get();
    }

    private static void measure(Mob mob, LivingEntity by, double life, double harm) {
        var health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(Math.max(10, strength(by) * life));
        var blow = mob.getAttribute(Attributes.ATTACK_DAMAGE);                  // by the body alone: a strong arm is no reason to be hit harder
        if (blow != null) blow.setBaseValue(Math.max(2, Math.max(20, by.getMaxHealth()) * BridgeConfig.LABYRINTH_STRENGTH.get() * harm));
        mob.getPersistentData().putBoolean(NpcScaling.MEASURED_TAG, true);
        mob.setHealth(mob.getMaxHealth());
    }

    @Nullable
    private static Mob dweller(ServerLevel level, State s, ServerPlayer p, int f, int room, String id, double life, double harm, double size) {
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(id)).orElse(null);
        if (type == null || level.getDifficulty() == Difficulty.PEACEFUL || !(type.create(level) instanceof Mob mob)) return null;
        place(level, s, mob, f, room);
        EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.STRUCTURE, null);
        if (mob.isBaby()) mob.setBaby(false);
        var scale = mob.getAttribute(Attributes.SCALE);
        if (scale != null && size != 1) scale.setBaseValue(size);
        measure(mob, p, life, harm);
        mob.setPersistenceRequired();
        if (!level.addFreshEntity(mob)) return null;
        mob.setTarget(p);
        level.sendParticles(ParticleTypes.SOUL, mob.getX(), mob.getY() + 0.5, mob.getZ(), 10, 0.3, 0.5, 0.3, 0.02);
        return mob;
    }

    /** Somewhere in the room where it fits. */
    private static void place(ServerLevel level, State s, Mob mob, int f, int room) {
        for (int i = 0; i < 16; i++) {
            BlockPos at = s.plan().at(f, room, 2 + level.random.nextInt(9), 1, 2 + level.random.nextInt(9));
            mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.random.nextFloat() * 360, 0);
            if (level.noCollision(mob)) return;
        }
        BlockPos at = s.plan().at(f, room, 6, 1, 4);
        mob.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
    }

    /** Their own reflection steps out before them. */
    private static SpiritMirrorItem.Shade mirrored(ServerLevel level, ServerPlayer p, double life, double harm) {
        SpiritMirrorItem.Shade shade = SpiritMirrorItem.Shade.step(level, p, true, 1, 0);
        measure(shade, p, life, harm);
        return shade;
    }

    private static void arrows(ServerLevel level, State s, ServerPlayer p, int room) {
        level.playSound(null, p.blockPosition(), SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 1.2f, 0.7f);
        double harm = Math.max(20, p.getMaxHealth()) * BridgeConfig.LABYRINTH_STRENGTH.get() * 0.05;
        LabyrinthPlan plan = s.plan();
        for (int volley = 0; volley < 3; volley++) later(level, 14 + volley * 10, () -> {
            if (p.hasDisconnected() || p.level() != level) return;
            level.playSound(null, p.blockPosition(), SoundEvents.DISPENSER_LAUNCH, SoundSource.BLOCKS, 1f, 0.8f);
            for (int i = 0; i < 4; i++) {
                int along = 2 + level.random.nextInt(9), side = i < 2 ? 1 : 11;
                BlockPos from = i % 2 == 0 ? plan.at(0, room, side, 3, along) : plan.at(0, room, along, 3, side);
                if (!level.getBlockState(from).isAir()) continue;
                Arrow arrow = new Arrow(level, from.getX() + 0.5, from.getY() + 0.5, from.getZ() + 0.5, new ItemStack(Items.ARROW), null);
                Vec3 to = p.getEyePosition().subtract(arrow.position());
                arrow.shoot(to.x, to.y, to.z, 1.4f, 6);
                arrow.setBaseDamage(harm / 1.4);                                // it is multiplied by the speed
                arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
                level.addFreshEntity(arrow);
            }
        });
    }

    private static void whisper(ServerLevel level, ServerPlayer p) {
        var sanity = p.getData(ModAttachments.SANITY_COMPONENT);
        if (BeyonderData.isBeyonder(p) && sanity.getSanity() > 0.3f) sanity.increaseSanityAndSyncIgnoreSequence(-0.008f, p);
        if (level.random.nextInt(3) != 0) return;
        p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false));
        p.displayClientMessage(Component.translatable("tensuralotm.labyrinth.whisper." + (1 + level.random.nextInt(4))).withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC), true);
        p.playNotifySound(SoundEvents.SOUL_ESCAPE.value(), SoundSource.AMBIENT, 1f, 0.5f);
    }

    // ---- those who guard the way ------------------------------------------------------------------------------------
    private static void guard(ServerLevel level, State s, ServerPlayer p, int f, int room) {
        if (s.opened > f + 1) return;
        s.guards.clear();
        switch (f) {
            case 0 -> {
                add(s, dweller(level, s, p, f, room, "lotmcraft:ancient_wraith", 4, 0.13, 1.4));
                add(s, dweller(level, s, p, f, room, "minecraft:skeleton", 0.6, 0.07, 1));
            }
            case 1 -> {
                if (level.getDifficulty() == Difficulty.PEACEFUL) break;
                for (ServerPlayer o : level.players()) {                       // everyone who came meets themself
                    if (o.distanceToSqr(p) > 24 * 24 || LabyrinthPlan.floorAt(o.getY()) != 1 || o.isSpectator()) continue;
                    SpiritMirrorItem.Shade own = mirrored(level, o, 3.5, 0.14);
                    own.stay();
                    add(s, own);
                }
            }
            case 2 -> add(s, dweller(level, s, p, f, room, "lotmcraft:deep_sea_naga", 5, 0.15, 1.5));
            default -> {
                if (level.getDifficulty() == Difficulty.PEACEFUL) break;
                for (int i = 0; i < 4; i++) {
                    BeyonderNPCEntity cultist = new BeyonderNPCEntity(ModEntities.BEYONDER_NPC.get(), level, true, "hanged_man", 7);
                    BlockPos at = s.plan().at(f, room, i % 2 == 0 ? 5 : 7, 1, i < 2 ? 5 : 7);
                    cultist.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
                    cultist.setCustomName(Component.translatable("tensuralotm.labyrinth.cultist"));
                    cultist.setPersistenceRequired();
                    if (level.addFreshEntity(cultist)) add(s, cultist);
                }
                s.ritualEnds = level.getGameTime() + RITUAL_TICKS;
                tell(level, Component.translatable("tensuralotm.labyrinth.ritual").withStyle(ChatFormatting.RED));
            }
        }
        s.setDirty();
        if (s.guards.isEmpty()) {
            TensuraLotm.LOGGER.warn("Nobody came to guard floor {} of the labyrinth, so its way down opens", f + 1);
            cleared(level, s, f);
        } else {
            sound(level, p.blockPosition(), SoundEvents.WARDEN_NEARBY_CLOSER, 0.7f);
        }
    }

    private static void add(State s, @Nullable Mob mob) {
        if (mob != null) s.guards.add(mob.getUUID());
    }

    private static void sound(ServerLevel level, BlockPos at, SoundEvent what, float pitch) {
        level.playSound(null, at, what, SoundSource.HOSTILE, 1.5f, pitch);
    }

    /** Every second until the four are dead or it is done. */
    private static void ritual(ServerLevel level, State s, long now) {
        List<ServerPlayer> there = new ArrayList<>();
        for (ServerPlayer p : level.players()) if (p.isAlive() && !p.isSpectator() && LabyrinthPlan.floorAt(p.getY()) == 3) there.add(p);
        long left = (s.ritualEnds - now) / 20;
        if (left > 0) {
            Component text = Component.translatable("tensuralotm.labyrinth.ritual.left", left, s.guards.size()).withStyle(ChatFormatting.RED);
            for (ServerPlayer p : there) p.displayClientMessage(text, true);
            return;
        }
        s.ritualEnds = 0;
        for (UUID id : List.copyOf(s.guards)) if (level.getEntity(id) instanceof LivingEntity e) e.discard();       // it took them first
        s.guards.clear();
        s.setDirty();
        int room = s.plan().floors[3].exit();
        if (there.isEmpty()) {                                                 // nobody saw it: it begins again for the next
            s.visited[3] &= ~(1 << room);
            return;
        }
        add(s, dweller(level, s, there.getFirst(), 3, room, "lotmcraft:six_winged_gargoyle", 8, 0.18, 1.9));
        tell(level, Component.translatable("tensuralotm.labyrinth.ritual.done").withStyle(ChatFormatting.DARK_RED));
        sound(level, s.plan().at(3, room, 6, 2, 6), SoundEvents.WITHER_SPAWN, 0.7f);
        if (s.guards.isEmpty()) cleared(level, s, 3);
    }

    private static void wake(ServerLevel level, State s) {
        s.guards.clear();
        BlockPos bed = s.plan().bed();
        int seq = BridgeConfig.LABYRINTH_SLEEPER.get();
        List<String> able = BeyonderData.implementedPathways.stream().filter(p -> ClubJobs.recipe(p, seq) != null).toList();
        if (level.getDifficulty() != Difficulty.PEACEFUL && !able.isEmpty()) {
            LostControlEntity sleeper = new LostControlEntity(level, able.get(level.random.nextInt(able.size())), seq, LostControlEntity.FACELESS);
            sleeper.moveTo(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5, 90, 0);
            sleeper.yBodyRot = sleeper.yHeadRot = 90;
            sleeper.setPersistenceRequired();
            if (level.addFreshEntity(sleeper)) add(s, sleeper);
        }
        sound(level, bed, SoundEvents.WARDEN_EMERGE, 0.8f);
        tell(level, Component.translatable("tensuralotm.labyrinth.wakes").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
        s.setDirty();
        if (s.guards.isEmpty()) cleared(level, s, LabyrinthPlan.HALL);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGuardDeath(LivingDeathEvent e) {
        if (!(e.getEntity().level() instanceof ServerLevel level) || level.dimension() != DIMENSION || e.getEntity() instanceof Player) return;
        State s = state(level);
        if (s.guards.remove(e.getEntity().getUUID())) fallen(level, s);
    }

    private static void fallen(ServerLevel level, State s) {
        s.setDirty();
        if (s.guards.isEmpty()) cleared(level, s, s.opened - 1);
    }

    /** A guardian somebody took for themself no longer guards. One that is simply gone comes again when somebody stands in its room. */
    private static void watchGuards(ServerLevel level, State s) {
        if (s.guards.isEmpty()) return;
        boolean seen = false, taken = false;
        for (UUID id : List.copyOf(s.guards)) {
            if (!(level.getEntity(id) instanceof LivingEntity e)) continue;
            seen = true;
            var existence = TensuraStorages.getExistenceFrom(e);
            if (MarionetteUtils.isMarionette(e) || existence != null && existence.getPermanentOwner() != null) taken |= s.guards.remove(id);
        }
        if (taken) {
            fallen(level, s);
            return;
        }
        if (seen) return;
        LabyrinthPlan plan = s.plan();
        int f = s.opened - 1;
        boolean hall = f == LabyrinthPlan.HALL;
        int room = hall ? 0 : plan.floors[f].exit();
        for (ServerPlayer p : level.players()) {
            if (!p.isAlive() || p.isSpectator() || LabyrinthPlan.floorAt(p.getY()) != f) continue;
            if (hall ? p.blockPosition().distSqr(plan.bed()) > 13 * 13 : plan.roomAt(p.getX(), p.getZ()) != room) continue;
            s.guards.clear();
            s.ritualEnds = 0;
            s.visited[f] &= ~(1 << room);
            s.setDirty();
            return;
        }
    }

    private static void cleared(ServerLevel level, State s, int f) {
        s.ritualEnds = 0;
        s.setDirty();
        if (f < LabyrinthPlan.HALL) {
            s.opened = Math.max(s.opened, f + 2);
            return;
        }
        s.clearedAt = level.getGameTime();
        LabyrinthPlan plan = s.plan();
        for (ServerPlayer p : level.players()) TOUCHED.put(p.getUUID(), p.server.getTickCount() + 60);          // the mist may rise around them
        plan.openWayHome((pos, block) -> level.setBlock(pos, block, Block.UPDATE_ALL));
        for (ServerPlayer p : List.copyOf(level.players())) {
            if (LabyrinthPlan.floorAt(p.getY()) != LabyrinthPlan.HALL || !plan.inHall(p.getX(), p.getZ()) || p.isSpectator()) continue;
            p.sendSystemMessage(Component.translatable("tensuralotm.labyrinth.won", BridgeConfig.LABYRINTH_REST_DAYS.get()).withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
            ColossusReward.give(p, ColossusReward.find(p, p.getRandom(), BridgeConfig.LABYRINTH_SLEEPER.get(), BridgeConfig.LABYRINTH_ARTIFACT_CHANCE.get() * 2));
        }
    }

    // ---- what lies in it --------------------------------------------------------------------------------------------
    private static void fillChests(ServerLevel level, State s, int f) {
        LabyrinthPlan.Kind[] rooms = s.plan().floors[f].rooms();
        for (int c = 0; c < rooms.length; c++) {
            if (rooms[c] != LabyrinthPlan.Kind.TREASURE) continue;
            if (!(level.getBlockEntity(s.plan().chest(f, c)) instanceof ChestBlockEntity chest)) {
                TensuraLotm.LOGGER.warn("A chest is missing on floor {} of the labyrinth", f + 1);
                continue;
            }
            for (ItemStack stack : loot(f, s.pathway, level.random)) {
                int slot = level.random.nextInt(chest.getContainerSize());
                while (!chest.getItem(slot).isEmpty()) slot = (slot + 1) % chest.getContainerSize();
                chest.setItem(slot, stack);
            }
        }
    }

    private static final int[] LESSER = {9, 8, 7, 6}, FORMULA = {-1, 8, 7, 6};
    private static final double[] FORMULA_CHANCE = {0, 0.8, 0.6, 0.5};

    /** What a chest of a floor (0 to 3) holds. Half of them are meant for {@code own}, the pathway of whoever came first. */
    public static List<ItemStack> loot(int f, String own, RandomSource r) {
        List<String> all = BeyonderData.implementedPathways;
        String pathway = all.contains(own) && r.nextBoolean() ? own : all.get(r.nextInt(all.size()));
        List<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(f < 2 ? Items.EMERALD : Items.DIAMOND, 2 + r.nextInt(3 + f)));
        out.add(new ItemStack(Items.GOLDEN_APPLE, 1 + r.nextInt(2)));
        PotionRecipe lesser = ClubJobs.recipe(pathway, LESSER[f]);
        if (lesser != null) {
            for (ItemStack i : lesser.supplementaryIngredients()) if (!i.isEmpty()) out.add(i.copy());
            if (f >= 2 && r.nextBoolean() && !lesser.mainIngredient().isEmpty()) out.add(lesser.mainIngredient().copy());
        }
        if (r.nextDouble() < FORMULA_CHANCE[f]) {
            var formula = PotionRecipeItemHandler.selectRecipeOfPathwayAndSequence(pathway, f == 1 && r.nextBoolean() ? 9 : FORMULA[f]);
            if (formula != null) out.add(new ItemStack(formula));
        }
        if (f == 3 && r.nextDouble() < BridgeConfig.LABYRINTH_ARTIFACT_CHANCE.get() * 0.5) out.add(ColossusReward.artifact(r));
        return out;
    }

    // ---- nobody digs through it -------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (e.getLevel() instanceof ServerLevel l && l.dimension() == DIMENSION && !e.getPlayer().isCreative()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof ServerLevel l && l.dimension() == DIMENSION && !(e.getEntity() instanceof Player p && p.isCreative())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate e) {
        if (e.getLevel().dimension() == DIMENSION) e.getAffectedBlocks().clear();
    }

    // ---- for operators and tests ------------------------------------------------------------------------------------
    /** Another labyrinth, for whoever goes in next. */
    public static void renew(ServerPlayer p) {
        ServerLevel level = world(p.server);
        if (level != null) renew(state(level), p.getRandom().nextLong(), pathwayOf(p));
    }

    /** Opens the way down to a floor (1 to 5) without its guardians. */
    public static void open(MinecraftServer server, int floor) {
        ServerLevel level = world(server);
        if (level == null) return;
        State s = state(level);
        if (s.number == 0) renew(s, level.random.nextLong(), "");
        for (UUID id : List.copyOf(s.guards)) if (level.getEntity(id) instanceof LivingEntity e) e.discard();
        s.guards.clear();
        s.ritualEnds = 0;
        s.opened = Math.max(s.opened, Math.clamp(floor, 1, LabyrinthPlan.FLOORS));
        s.setDirty();
    }

    /** @param guards those still alive who guard the way down, or the Sleeper */
    public record Status(int number, int built, int opened, Set<UUID> guards, boolean cleared) {}

    public static Status status(MinecraftServer server) {
        State s = state(world(server));
        return new Status(s.number, s.built, s.opened, Set.copyOf(s.guards), s.clearedAt >= 0);
    }

    /** A place to stand in the first room of a kind on a floor (1 to 4), or beside the Sleeper (5); null if there is no such room. */
    @Nullable
    public static Vec3 room(MinecraftServer server, int floor, String kind) {
        LabyrinthPlan plan = state(world(server)).plan();
        if (floor == LabyrinthPlan.FLOORS) return Vec3.atBottomCenterOf(plan.bed().offset(-8, 0, 0));
        LabyrinthPlan.Kind[] rooms = plan.floors[floor - 1].rooms();
        for (int c = 0; c < rooms.length; c++) if (rooms[c].name().equals(kind)) return Vec3.atBottomCenterOf(plan.at(floor - 1, c, 6, 1, 4));
        return null;
    }

    /** Whether every room of every floor can be reached from its start, for any seed. */
    public static boolean solvable(long seed) {
        for (LabyrinthPlan.Floor f : new LabyrinthPlan(seed, 1).floors) {
            for (int far : LabyrinthPlan.distances(f.start(), f.east(), f.south())) if (far < 0) return false;
        }
        return true;
    }
}
