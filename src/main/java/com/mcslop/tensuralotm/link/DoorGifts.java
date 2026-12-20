package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.artifact.SelenaAshesItem;
import com.mcslop.tensuralotm.mixin.PuppeteeringAccess;
import com.mcslop.tensuralotm.skill.LordOfMysteriesSkill;
import com.mcslop.tensuralotm.skill.SefirahSkill;
import de.jakob.lotm.LOTMCraft;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.MarionetteUtils;
import de.jakob.lotm.beyonders.sefirah.SefirahHandler;
import de.jakob.lotm.damage.ModDamageTypes;
import de.jakob.lotm.effect.ModEffects;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.helper.ReviveHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the Door of Light gives to the castle's owner, as in the novel:
 *  - from Sequence 4 they can look through it at somebody they have divined, however far away and in whatever world, and
 *    take hold of that one's Spirit Body Threads from there. It takes a while, a blow to the one held tears them loose, and
 *    nobody who stands above the owner can be held;
 *  - the cocoons around it: rarely, when nothing else saves the owner, one of them opens and they wake in the castle.
 *    LOTMCraft's Miracle of Resurrection (Fool, Sequence 2) comes before it;
 *  - from Sequence 1, when their hold on the castle is firm, its mark shows on their forehead.
 */
public final class DoorGifts {
    private DoorGifts() {}

    private static final int SECOND = 20, PALE = 0xcfe0ff, GRAY = 0x9aa3b5, RED = 0xd0605c;
    private static final String THREADS_REST = "tensuralotm_door_threads", COCOON_REST = "tensuralotm_cocoon";
    private static final int LOOK = 30 * SECOND;

    // ---- packets -------------------------------------------------------------------------------------------------------
    /**
     * Who is seen in the Door. The first one carries what is needed to draw them; {@code looks} is empty in the rest.
     * @param kind entity type, or "" once the Door shows nobody
     * @param held 0 to 1, how far the threads have got; -1 while only looking
     */
    public record Sight(String kind, UUID who, CompoundTag looks, float held) implements CustomPacketPayload {
        public static final Type<Sight> TYPE = new Type<>(TensuraLotm.id("door_sight"));
        static final StreamCodec<RegistryFriendlyByteBuf, Sight> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Sight::kind, net.minecraft.core.UUIDUtil.STREAM_CODEC, Sight::who,
                ByteBufCodecs.TRUSTED_COMPOUND_TAG, Sight::looks, ByteBufCodecs.FLOAT, Sight::held, Sight::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Does this player carry the Door's mark on their forehead? */
    public record Mark(int entityId, boolean on) implements CustomPacketPayload {
        public static final Type<Mark> TYPE = new Type<>(TensuraLotm.id("door_mark"));
        static final StreamCodec<RegistryFriendlyByteBuf, Mark> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Mark::entityId, ByteBufCodecs.BOOL, Mark::on, Mark::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client side; plain data, so a dedicated server can load this. */
    public static volatile Sight clientSight;
    public static final Set<Integer> CLIENT_MARKED = ConcurrentHashMap.newKeySet();

    public static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar(TensuraLotm.MODID).optional();
        r.playToClient(Sight.TYPE, Sight.CODEC, (s, context) -> context.enqueueWork(() -> {
            Sight old = clientSight;
            if (s.kind().isEmpty()) clientSight = null;
            else if (!s.looks().isEmpty() || old == null) clientSight = s;
            else clientSight = new Sight(s.kind(), s.who(), old.looks(), s.held());
        }));
        r.playToClient(Mark.TYPE, Mark.CODEC, (m, context) -> context.enqueueWork(() -> {
            if (m.on()) CLIENT_MARKED.add(m.entityId());
            else CLIENT_MARKED.remove(m.entityId());
        }));
    }

    private static void send(ServerPlayer p, CustomPacketPayload payload) {
        if (p.connection != null && p.connection.hasChannel(payload.type())) PacketDistributor.sendToPlayer(p, payload);
    }

    // ---- through the Door ------------------------------------------------------------------------------------------------
    /** The being an owner divined last: the only one the Door can show. */
    private record Seen(ResourceKey<Level> world, UUID who) {}

    private static final class Hold {
        final LivingEntity target;
        final boolean threads;
        final int time;
        final float strength;
        int age;
        float health;

        Hold(ServerPlayer p, LivingEntity target, boolean threads, int time) {
            this.target = target;
            this.threads = threads;
            this.time = time;
            health = target.getHealth();
            strength = p.getHealth();
        }
    }

    private static final Map<UUID, Seen> SEEN = new HashMap<>();
    private static final Map<UUID, Hold> HOLDS = new HashMap<>();

    public static void saw(ServerPlayer p, LivingEntity e) {
        SEEN.put(p.getUUID(), new Seen(e.level().dimension(), e.getUUID()));
    }

    static void forget(ServerPlayer p) {
        SEEN.remove(p.getUUID());
    }

    /** Whether the Door can show the one this owner last divined. */
    public static boolean reaches(ServerPlayer p) {
        return SEEN.containsKey(p.getUUID()) && mayReach(p);
    }

    private static boolean mayReach(ServerPlayer p) {
        return BridgeConfig.DOOR_THREADS.get() && BeyonderData.isBeyonder(p) && BeyonderData.getSequence(p) <= BridgeConfig.DOOR_THREADS_SEQUENCE.get();
    }

    /** Is somebody held or watched through the Door by this owner? */
    public static boolean holds(ServerPlayer p) {
        return HOLDS.containsKey(p.getUUID());
    }

    /** How long it takes to make a marionette of them from here, in ticks; -1 if they stand above the owner. */
    public static int timeFor(ServerPlayer p, LivingEntity target) {
        int mine = BeyonderData.getSequence(p), theirs = PowerLadder.equivalentSequence(target);
        if (BeyonderData.isBeyonder(target)) theirs = Math.min(theirs, BeyonderData.getSequence(target));
        if (theirs < mine) return -1;
        int seconds = 80 >> Math.min(3, theirs - mine);
        return SECOND * (LordOfMysteriesSkill.isBoss(target) ? seconds * 2 : seconds);
    }

    /** @param threads false: only look at them */
    public static boolean reach(ServerPlayer p, boolean threads) {
        if (!CastleDivination.mayDivine(p)) return false;
        if (!mayReach(p)) {
            tell(p, "closed", RED, BridgeConfig.DOOR_THREADS_SEQUENCE.get());
            return false;
        }
        if (p.position().distanceTo(CastleDivination.DOOR) > CastleDivination.DOOR_REACH) {
            tell(p, "far", GRAY);
            return false;
        }
        Seen seen = SEEN.get(p.getUUID());
        ServerLevel world = seen == null ? null : p.server.getLevel(seen.world);
        LivingEntity target = world != null && world.getEntity(seen.who) instanceof LivingEntity e ? e : seen == null ? null : p.server.getPlayerList().getPlayer(seen.who);
        if (target == null || !target.isAlive()) {
            tell(p, "gone", GRAY);
            return false;
        }
        if (HOLDS.containsKey(p.getUUID())) end(p, null);
        int time = LOOK;
        if (threads) {
            long now = p.server.overworld().getGameTime(), ready = p.getPersistentData().getLong(THREADS_REST);
            long rest = BridgeConfig.DOOR_THREADS_REST.get() * 20L;
            if (ready > now && ready - now <= rest && !p.isCreative()) {
                tell(p, "rests", GRAY, (ready - now + 19) / 20);
                return false;
            }
            if (Allegiance.sameSide(p, target) || MarionetteUtils.isMarionette(target)) {
                tell(p, "own", GRAY, target.getName());
                return false;
            }
            if (target instanceof ServerPlayer other && (other.isCreative() || other.isSpectator() || !p.canHarmPlayer(other))) {
                tell(p, "safe", GRAY, target.getName());
                return false;
            }
            time = timeFor(p, target);
            if (time < 0) {                                                  // whoever looks at what stands above them is seen
                tell(p, "above", RED, target.getName());
                p.addEffect(new MobEffectInstance(ModEffects.LOOSING_CONTROL, 8 * SECOND, 5, false, false, false));
                rest(p);
                return false;
            }
            if (target instanceof ServerPlayer other) other.sendSystemMessage(Component.translatable("tensuralotm.door_reach.felt").withColor(0xa26fc9));
        }
        Hold h = new Hold(p, target, threads, time);
        HOLDS.put(p.getUUID(), h);
        CompoundTag looks = new CompoundTag();
        if (!(target instanceof Player)) {
            target.saveWithoutId(looks);
            for (String heavy : new String[]{"Brain", "Offers", "Inventory", "Items"}) looks.remove(heavy);
            if (looks.sizeInBytes() > 200_000) looks = new CompoundTag();
        }
        looks.putString("tensuralotm_name", target.getName().getString());
        send(p, new Sight(kind(target), target.getUUID(), looks, threads ? 0 : -1));
        tell(p, threads ? "begins" : "shows", PALE, target.getName(), time / SECOND);
        p.playNotifySound(ModSounds.DOOR_OPEN.get(), SoundSource.PLAYERS, 0.8f, threads ? 0.8f : 1.1f);
        return true;
    }

    private static String kind(LivingEntity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString();
    }

    private static void rest(ServerPlayer p) {
        p.getPersistentData().putLong(THREADS_REST, p.server.overworld().getGameTime() + BridgeConfig.DOOR_THREADS_REST.get() * 20L);
    }

    /** Lets go. @param why what to tell them, or null */
    private static void end(ServerPlayer p, String why, Object... args) {
        Hold h = HOLDS.remove(p.getUUID());
        send(p, new Sight("", p.getUUID(), new CompoundTag(), 0));
        if (h != null && h.threads) rest(p);
        if (why != null) tell(p, why, why.equals("turned") ? PALE : GRAY, args);
    }

    private static void hold(ServerPlayer p, Hold h) {
        LivingEntity t = h.target;
        if (!p.isAlive() || !CastleDivination.mayDivine(p)) {
            end(p, null);
            return;
        }
        if (p.position().distanceTo(CastleDivination.DOOR) > CastleDivination.DOOR_REACH + 3) {
            end(p, "let_go", t.getName());
            return;
        }
        if (!t.isAlive() || t.isRemoved()) {
            end(p, "gone");
            return;
        }
        if (p.isShiftKeyDown() && h.age > SECOND) {
            end(p, "let_go", t.getName());
            return;
        }
        h.age++;
        if (!h.threads) {
            if (h.age >= h.time) end(p, null);
            else if (h.age % 10 == 0) send(p, new Sight(kind(t), t.getUUID(), new CompoundTag(), -1));
            return;
        }
        float price = 0.4f * BeyonderData.getMaxSpirituality(p) / h.time;       // two fifths of all they have, over the whole time
        boolean weak = !p.hasInfiniteMaterials() && BeyonderData.getSpirituality(p) < price;
        if (t.getHealth() < h.health * 0.95f || p.getHealth() < h.strength * 0.5f || weak) {
            end(p, weak ? "weak" : "torn", t.getName());
            return;
        }
        h.health = t.getHealth();
        if (!p.hasInfiniteMaterials()) BeyonderData.reduceSpirituality(p, price);
        float held = h.age / (float) h.time;
        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SECOND, 4, false, false, false));
        if (held >= 0.2f) {
            t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 2 * SECOND, 0, false, false, false));
            t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 5 * SECOND, 0, false, false, false));
        }
        if (held >= 0.6f) t.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 5 * SECOND, 2, false, false, false));
        if (h.age % 4 == 0 && t.level() instanceof ServerLevel world) {       // there, the threads run up into nothing
            for (int i = 0; i < 4; i++) {
                double up = 0.6 + 1.1 * i + 0.25 * (h.age % 16) / 4.0;
                world.sendParticles(ParticleTypes.END_ROD, t.getX(), t.getY() + t.getBbHeight() * 0.8 + up, t.getZ(), 1, 0.12, 0.1, 0.12, 0);
            }
        }
        if (h.age % 10 == 0) {
            send(p, new Sight(kind(t), t.getUUID(), new CompoundTag(), held));
            p.displayClientMessage(Component.translatable("tensuralotm.door_reach.holding", t.getName(), Math.round(held * 100)).withColor(0xa26fc9), true);
        }
        if (h.age >= h.time) turn(p, t);
    }

    private static void turn(ServerPlayer p, LivingEntity t) {
        int room = switch (BeyonderData.getSequence(p)) {                       // what LOTMCraft's Puppeteering allows
            case 0 -> 500;
            case 1 -> 250;
            case 2 -> 100;
            case 3 -> 50;
            default -> 20;
        };
        if (p.getData(ModAttachments.MARIONETTE_OWNER_COMPONENT).getMarionettes().size() >= room
                || !(LOTMCraft.abilityHandler.getById("puppeteering_ability") instanceof PuppeteeringAccess threads)) {
            end(p, "full", room);
            return;
        }
        Component name = t.getName();
        threads.tensuralotm$turn(t, p);
        end(p, "turned", name);
        p.playNotifySound(SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2f, 0.6f);
    }

    // ---- the cocoons -------------------------------------------------------------------------------------------------------
    private static boolean promised(DamageSource source) {
        return source.is(DamageTypes.GENERIC_KILL) || source.is(ModDamageTypes.LOOSING_CONTROL) || source.is(SelenaAshesItem.HEART_GIVEN);
    }

    /** Before anything is taken from the dead. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.getHealth() > 0 || !BridgeConfig.COCOONS.get() || promised(event.getSource())) return;
        if (!LordOfMysteries.ownsCastle(p) || p.level().dimension() == BehindTheDoor.WORLD) return;
        long now = p.server.overworld().getGameTime(), ready = p.getPersistentData().getLong(COCOON_REST), rest = BridgeConfig.COCOON_REST.get() * 20L;
        if (ready > now && ready - now <= rest) return;
        if (!ReviveHelper.tryRevive(event, ReviveHelper.ReviveOptions.create().health(0.4f).clearEffects(ReviveHelper.EffectClear.HARMFUL).restoreAir(true).protection(5 * SECOND))) return;
        p.getPersistentData().putLong(COCOON_REST, now + rest);
        p.invulnerableTime = 3 * SECOND;
        p.stopRiding();
        p.level().playSound(null, p.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 2f, 0.5f);
        com.mcslop.tensuralotm.link.PowerLooks.mist(p);
        SignaturePowers.later(1, () -> wake(p));
    }

    /** In the castle, before the Door. The way back leads to their bed, not to what killed them. */
    private static void wake(ServerPlayer p) {
        if (p.hasDisconnected() || !p.isAlive()) return;
        if (CastleAura.isCastle(p.level())) SefirahHandler.leaveSefirah(p, false);
        ServerLevel home = p.server.getLevel(p.getRespawnDimension());
        BlockPos bed = p.getRespawnPosition();
        if (home == null || bed == null) {
            home = p.server.overworld();
            bed = home.getSharedSpawnPos();
        }
        Vec3 spot = CastleDivination.footing(home, bed, true);
        if (spot == null) spot = Vec3.atBottomCenterOf(bed);
        p.teleportTo(home, spot.x, spot.y, spot.z, p.getYRot(), 0);
        SefirahHandler.teleportToSefirot(p, SefirahSkill.CASTLE, false);
        if (CastleAura.isCastle(p.level())) p.teleportTo(p.serverLevel(), CastleDivination.DOOR.x - 6, -60, CastleDivination.DOOR.z, -90, -8);
        p.fallDistance = 0;
        var mind = p.getData(ModAttachments.SANITY_COMPONENT);
        if (mind.getSanity() > 0.3f) mind.setSanityAndSync(Math.max(0.3f, mind.getSanity() - 0.3f), p);
        p.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT).disableAbilityUsageForTime("tensuralotm_cocoon", 30 * SECOND, p);
        if (p.connection != null) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(15, 70, 30));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("tensuralotm.cocoon.opens").withColor(GRAY)));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.empty()));
        }
        p.sendSystemMessage(Component.translatable("tensuralotm.cocoon.woke", Math.max(1, BridgeConfig.COCOON_REST.get() / 60)).withColor(PALE));
        p.playNotifySound(ModSounds.DOOR_RISE.get(), SoundSource.PLAYERS, 0.8f, 0.8f);
        com.mcslop.tensuralotm.link.PowerLooks.mist(p);
    }

    // ---- the mark ------------------------------------------------------------------------------------------------------------
    private static final Map<UUID, Boolean> MARKED = new ConcurrentHashMap<>();

    /** The castle is firmly theirs. Hidden with the Uniqueness ("Conceal"). */
    public static boolean marked(ServerPlayer p) {
        return BridgeConfig.DOOR_MARK.get() && LordOfMysteries.ownsCastle(p) && LordOfMysteries.castleSequence(p) <= 1
                && !p.getPersistentData().getBoolean(UniquenessLooks.CONCEALED_TAG);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Hold h = HOLDS.get(p.getUUID());
        if (h != null) hold(p, h);
        if (p.tickCount % 20 != 7) return;
        boolean now = marked(p);
        Boolean before = MARKED.put(p.getUUID(), now);
        if (now != (before != null && before)) PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Mark(p.getId(), now));
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer holder && event.getEntity() instanceof ServerPlayer viewer && marked(holder)) send(viewer, new Mark(holder.getId(), true));
    }

    /** Their client has a new entity, or a new world, and knows nothing yet. */
    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        MARKED.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        MARKED.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        MARKED.remove(id);
        SEEN.remove(id);
        HOLDS.remove(id);
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        MARKED.clear();
        SEEN.clear();
        HOLDS.clear();
    }

    private static void tell(ServerPlayer p, String key, int color, Object... args) {
        Component line = Component.translatable("tensuralotm.door_reach." + key, args).withColor(color);
        p.displayClientMessage(line, true);
        p.sendSystemMessage(line);
    }
}
