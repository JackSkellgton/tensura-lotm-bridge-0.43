package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.TensuraLotm;
import de.jakob.lotm.attachments.ModAttachments;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Behind the Door of Light. In the novel, to make the Sefirah Castle wholly his own Klein had to fall asleep and hold out
 * against the will of the Celestial Worthy that still slept in it; a god's dream, the dark river and his anchors helped him.
 * When he woke, time stood still everywhere and the Lord of Mysteries was back.
 *
 * So here: a Sequence 0 who has gathered the whole formula goes through the Door and falls asleep among the cocoons. In the
 * dream nobody has powers. Nine lights in the fog are their memories; the will of the Celestial Worthy wears their face and
 * hunts them, and all the while they slip away. Whoever believes in them holds them back (Followers, the Tarot Club).
 * With all nine the Door opens again: whoever reaches it wakes as the Lord of Mysteries. Whoever slips away wakes shaken and
 * may try again after a rest; nothing is used up.
 */
public final class BehindTheDoor {
    private BehindTheDoor() {}

    public static final ResourceKey<Level> WORLD = ResourceKey.create(Registries.DIMENSION, TensuraLotm.id("behind_the_door"));
    public static final int MEMORIES = 9;
    /** The dream's floor; the Door opens again in its middle (it looks west, as it does in the castle). */
    public static final double FLOOR = 1;
    private static final double EDGE = 72;
    private static final int GRACE = 80;
    private static final String RESTED = "tensuralotm_door_dream", WOKE = "tensuralotm_door_woke";
    private static final String STILLED = "behind_the_door";

    // ---- the dream ----------------------------------------------------------------------------------------------------------
    public static final int SLEEPS = 0, WAKES = 1, SLIPS = 2;

    /** One dream. Knows nothing of players, so that it can be tried without one. */
    public static final class Dream {
        public final List<Vec3> lights = new ArrayList<>();
        private final RandomSource random;
        private final double danger;
        public float self = 100;
        public int found, age, gathering = GRACE, cunning;
        public Vec3 shade;
        /** Set for the one tick in which it happens. */
        public boolean touched, remembered, opened;

        public Dream(RandomSource random, double danger) {
            this.random = random;
            this.danger = danger;
            for (int i = 0; i < MEMORIES; i++) {
                double a = (i + 0.15 + 0.7 * random.nextDouble()) * Math.PI * 2 / MEMORIES, r = 17 + 26 * random.nextDouble();
                lights.add(new Vec3(Math.cos(a) * r, FLOOR + 1.1, Math.sin(a) * r));
            }
            shade = new Vec3(26, FLOOR, 0);
        }

        public boolean door() {
            return found >= MEMORIES;
        }

        /** @param held how much of the slipping their believers hold back, 0 to 1 */
        public int step(Vec3 at, float held) {
            age++;
            touched = remembered = opened = false;
            self -= (float) (0.055 * danger * (1 - Mth.clamp(held, 0f, 0.9f)));
            for (int i = 0; i < lights.size(); i++) {
                Vec3 light = lights.get(i);
                if (Mth.square(light.x - at.x) + Mth.square(light.z - at.z) > 1.9 * 1.9 || Math.abs(at.y - FLOOR) > 4) continue;
                lights.remove(i);
                found++;
                remembered = true;
                opened = door();
                self = Math.min(100, self + 7);
                break;
            }
            hunt(at);
            if (self <= 0) {
                self = 0;
                return SLIPS;
            }
            return door() && at.x > -2.4 && at.x < 2.5 && Math.abs(at.z) < 5 ? WAKES : SLEEPS;
        }

        private void hunt(Vec3 at) {
            if (gathering > 0) {
                gathering--;
                return;
            }
            Vec3 way = new Vec3(at.x - shade.x, 0, at.z - shade.z);
            double far = way.length();
            if (far < 1.3) {
                touched = true;
                self -= (float) (20 * danger);
                away(at, 22, random.nextDouble() * Math.PI * 2);
                gathering = 60;
                return;
            }
            // it is cunning: now and then it stops following, and waits where they are going
            if (++cunning > 240) {
                Vec3 goal = goal(at);
                double dx = goal.x - at.x, dz = goal.z - at.z;
                if (dx * dx + dz * dz > 14 * 14) {
                    away(at, 11, Math.atan2(dz, dx) + 0.5 * (random.nextDouble() - 0.5));
                    gathering = 25;
                }
                cunning = 0;
                return;
            }
            double pace = Math.min(far, door() ? 0.255 : 0.172 + 0.009 * found);
            shade = shade.add(way.scale(pace / far));
        }

        private void away(Vec3 from, double far, double angle) {
            shade = new Vec3(from.x + Math.cos(angle) * far, FLOOR, from.z + Math.sin(angle) * far);
            cunning = 0;
        }

        /** The light they are most likely after; the Door once there is none left. */
        public Vec3 goal(Vec3 at) {
            Vec3 best = Vec3.ZERO;
            double near = Double.MAX_VALUE;
            for (Vec3 light : lights) {
                double d = light.distanceToSqr(at);
                if (d < near) {
                    near = d;
                    best = light;
                }
            }
            return best;
        }
    }

    private static final class Sleeper {
        final Dream dream;
        final ServerBossEvent bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.NOTCHED_10);
        int whispers;

        Sleeper(Dream dream) {
            this.dream = dream;
        }
    }

    private static final Map<UUID, Sleeper> ASLEEP = new HashMap<>();

    // ---- what the client draws (client/DreamView) ------------------------------------------------------------------------------
    /** @param found memories found, or -1 once the dream is over */
    public record State(float self, int found, boolean gathered, Vec3 shade, List<Vec3> lights) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(TensuraLotm.id("dream"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of((b, s) -> {
            b.writeFloat(s.self);
            b.writeInt(s.found);
            b.writeBoolean(s.gathered);
            b.writeVec3(s.shade);
            b.writeVarInt(s.lights.size());
            for (Vec3 light : s.lights) b.writeVec3(light);
        }, b -> {
            float self = b.readFloat();
            int found = b.readInt();
            boolean gathered = b.readBoolean();
            Vec3 shade = b.readVec3();
            List<Vec3> lights = new ArrayList<>();
            for (int i = Math.min(MEMORIES, b.readVarInt()); i > 0; i--) lights.add(b.readVec3());
            return new State(self, found, gathered, shade, lights);
        });

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static final State OVER = new State(0, -1, false, Vec3.ZERO, List.of());
    /** Set on the client alone. */
    public static volatile Consumer<State> view = s -> { };

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(TensuraLotm.MODID).optional().playToClient(State.TYPE, State.CODEC, (s, context) -> context.enqueueWork(() -> view.accept(s)));
    }

    private static void show(ServerPlayer p, State s) {
        if (p.connection != null && p.connection.hasChannel(State.TYPE)) PacketDistributor.sendToPlayer(p, s);
    }

    // ---- going in ---------------------------------------------------------------------------------------------------------------
    /** A true god of the castle's pathways who has gathered everything, and is not the Lord yet. */
    public static boolean waits(ServerPlayer p) {
        return BridgeConfig.LORD_THROUGH_DOOR.get() && !LordOfMysteries.isLord(p) && LordOfMysteries.castleSequence(p) == 0 && LordOfMysteries.complete(p);
    }

    public static boolean asleep(ServerPlayer p) {
        return ASLEEP.containsKey(p.getUUID());
    }

    /** Where a dreamer has to go next, or where they are when they are awake. */
    public static Vec3 goal(ServerPlayer p) {
        Sleeper s = ASLEEP.get(p.getUUID());
        return s == null ? p.position() : s.dream.goal(p.position());
    }

    /** The Door opens for the one it waited for. @return whether they went through */
    public static boolean enter(ServerPlayer p) {
        ServerLevel world = p.server.getLevel(WORLD);
        if (world == null || asleep(p)) return false;
        long now = p.server.overworld().getGameTime(), last = p.getPersistentData().getLong(RESTED), rest = BridgeConfig.DOOR_DREAM_REST.get() * 20L;
        if (last > 0 && now - last >= 0 && now - last < rest && !p.isCreative()) {
            say(p, Component.translatable("tensuralotm.door_dream.rests", (last + rest - now + 1199) / 1200));
            return false;
        }
        Sleeper s = new Sleeper(new Dream(p.getRandom(), BridgeConfig.DOOR_DREAM_DANGER.get()));
        ASLEEP.put(p.getUUID(), s);
        p.stopRiding();
        p.teleportTo(world, -9, FLOOR, 0.5, 90, 0);
        s.bar.addPlayer(p);
        hush(p);
        title(p, "tensuralotm.door_dream.begins");
        say(p, Component.translatable("tensuralotm.door_dream.waking").withColor(0x9fb0e0));
        sound(p, ModSounds.DOOR_OPEN.get(), 1f, 0.7f);
        return true;
    }

    /** In the dream everyone is what they were before the first potion. */
    private static void hush(ServerPlayer p) {
        p.getData(ModAttachments.DISABLED_ABILITIES_COMPONENT).disableAbilityUsageForTime(STILLED, 40, p);
        p.addEffect(new MobEffectInstance(TensuraMobEffects.getReference(TensuraMobEffects.ANTI_SKILL), 40, 0, false, false, false));
        if (!p.isCreative() && p.getAbilities().flying) {
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
        }
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.removeModifier(TensuraLotm.id(STILLED));
        double now = speed.getValue() / (p.isSprinting() ? 1.3 : 1);
        if (now > 0.0001) speed.addTransientModifier(new AttributeModifier(TensuraLotm.id(STILLED), 0.1 / now - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    // ---- dreaming ---------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Sleeper s = ASLEEP.get(p.getUUID());
        boolean here = p.level().dimension() == WORLD;
        if (s == null) {
            if (here && !p.isCreative() && !p.isSpectator()) back(p);          // the server was restarted in the middle of it
            else if (p.level().dimension() == CastleFogSync.CASTLE) rise(p);
            return;
        }
        if (!here || !p.isAlive()) {                                         // they tore themselves out of it
            lose(p, s, here);
            return;
        }
        if (p.tickCount % 10 == 0) hush(p);
        Vec3 at = p.position();
        if (at.x * at.x + at.z * at.z > EDGE * EDGE || at.y < FLOOR - 3) {   // the fog leads back
            double k = 30 / Math.max(1, Math.sqrt(at.x * at.x + at.z * at.z));
            p.teleportTo(p.serverLevel(), -at.x * k, FLOOR, -at.z * k, p.getYRot(), p.getXRot());
            return;
        }
        Dream d = s.dream;
        int how = d.step(at, Followers.anchorStrength(p));
        if (d.touched) {
            say(p, Component.translatable("tensuralotm.door_dream.touched").withColor(0x8fa0d8));
            sound(p, SoundEvents.WARDEN_SONIC_BOOM, 0.6f, 0.5f);
        }
        if (d.remembered) {
            sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 0.6f + 0.07f * d.found);
            sound(p, SoundEvents.BELL_RESONATE, 0.5f, 0.8f + 0.05f * d.found);
        }
        if (d.opened) {
            say(p, Component.translatable("tensuralotm.door_dream.door").withColor(0xcfe0ff));
            sound(p, ModSounds.DOOR_RISE.get(), 1f, 1f);
        }
        if (how == WAKES) {
            win(p, s);
            return;
        }
        if (how == SLIPS) {
            lose(p, s, true);
            return;
        }
        speak(p, s);
        if (d.age % 5 == 1) {
            s.bar.setProgress(Mth.clamp(d.self / 100, 0, 1));
            s.bar.setColor(d.self < 30 ? BossEvent.BossBarColor.RED : d.self < 60 ? BossEvent.BossBarColor.BLUE : BossEvent.BossBarColor.WHITE);
            s.bar.setName(d.door() ? Component.translatable("tensuralotm.door_dream.bar.door") : Component.translatable("tensuralotm.door_dream.bar", d.found, MEMORIES));
        }
        if (d.age % 2 == 0) show(p, new State(d.self, d.found, d.gathering <= 0, d.shade, List.copyOf(d.lights)));
    }

    /** The Celestial Worthy whispers the louder the more they slip; those who believe in them call them by name. */
    private static void speak(ServerPlayer p, Sleeper s) {
        Dream d = s.dream;
        if (s.whispers < 3 && d.self < 75 - 25 * s.whispers) {
            s.whispers++;
            say(p, Component.translatable("tensuralotm.door_dream.whisper." + s.whispers).withColor(0x6f7fc0));
            sound(p, SoundEvents.SOUL_ESCAPE.value(), 1.6f, 0.4f);
            return;
        }
        if (d.age % 260 != 200) return;
        List<String> names = Followers.names(p);
        if (names.isEmpty()) return;
        d.self = Math.min(100, d.self + 5);
        say(p, Component.translatable("tensuralotm.door_dream.called", names.get(p.getRandom().nextInt(names.size())), p.getGameProfile().getName()).withColor(0xffc98a));
        sound(p, SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 1.3f);
    }

    // ---- waking -----------------------------------------------------------------------------------------------------------------
    private static void end(ServerPlayer p, Sleeper s) {
        ASLEEP.remove(p.getUUID());
        s.bar.removeAllPlayers();
        show(p, OVER);
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(TensuraLotm.id(STILLED));
        p.removeEffect(TensuraMobEffects.getReference(TensuraMobEffects.ANTI_SKILL));
    }

    /** Before the Door, their back to it. */
    private static void back(ServerPlayer p) {
        ServerLevel castle = p.server.getLevel(CastleFogSync.CASTLE);
        if (castle != null && LordOfMysteries.ownsCastle(p)) {
            p.teleportTo(castle, CastleDivination.DOOR.x - 5, -60, CastleDivination.DOOR.z, 90, 0);
        } else {
            var spawn = p.server.overworld().getSharedSpawnPos();
            p.teleportTo(p.server.overworld(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
        }
    }

    private static void lose(ServerPlayer p, Sleeper s, boolean here) {
        end(p, s);
        p.getPersistentData().putLong(RESTED, Math.max(1, p.server.overworld().getGameTime()));
        if (!p.isAlive()) return;
        if (here) back(p);
        var mind = p.getData(ModAttachments.SANITY_COMPONENT);
        if (mind.getSanity() > 0.3f) mind.setSanityAndSync(Math.max(0.3f, mind.getSanity() - 0.25f), p);
        subtitle(p, Component.translatable("tensuralotm.door_dream.lost").withColor(0x8fa0d8));
        say(p, Component.translatable("tensuralotm.door_dream.lost.more").withColor(0x9aa3b5));
        sound(p, SoundEvents.WARDEN_HEARTBEAT, 1.5f, 0.5f);
    }

    private static void win(ServerPlayer p, Sleeper s) {
        end(p, s);
        p.getPersistentData().putLong(WOKE, Math.max(1, p.server.overworld().getGameTime()));   // kept, should the server close right now
        back(p);
    }

    /** A moment after waking, when the castle is before their eyes again. */
    private static void rise(ServerPlayer p) {
        long since = p.getPersistentData().getLong(WOKE), now = p.server.overworld().getGameTime();
        if (since == 0 || now >= since && now < since + 25) return;
        p.getPersistentData().remove(WOKE);
        if (LordOfMysteries.ascend(p)) Cutscenes.returned(p);
        else say(p, Component.translatable("tensuralotm.door_dream.incomplete").append(LordOfMysteries.describe(p)));
    }

    // ---- time stands still --------------------------------------------------------------------------------------------------------
    /** Server ticks until the world goes on; 0 when it already does. */
    private static int still;
    private static final Map<UUID, Vec3> HELD = new HashMap<>();

    /** When the Lord of Mysteries woke, time stood still everywhere. Vanilla's own freeze, so nothing of it is ever saved. */
    public static void stopTime(ServerPlayer lord, int ticks) {
        MinecraftServer server = lord.server;
        if (!BridgeConfig.TIME_STANDS_STILL.get() || still <= 0 && server.tickRateManager().isFrozen()) return;
        still = ticks;
        server.tickRateManager().setFrozen(true);
        HELD.clear();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (p != lord && !p.isSpectator() && !asleep(p)) HELD.put(p.getUUID(), p.position());
    }

    public static boolean timeStandsStill() {
        return still > 0;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (still <= 0) return;
        if (--still == 0) {
            event.getServer().tickRateManager().setFrozen(false);
            HELD.clear();
            return;
        }
        for (var held : HELD.entrySet()) {
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(held.getKey());
            Vec3 at = held.getValue();
            if (p != null && p.distanceToSqr(at) > 0.01 && p.distanceToSqr(at) < 400) p.teleportTo(at.x, at.y, at.z);
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        still = 0;
        HELD.clear();
        ASLEEP.clear();
    }

    // ---- the rules of the place -----------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (asleep(p) || still > 0 && HELD.containsKey(p.getUUID())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer().level().dimension() == WORLD && !event.getPlayer().isCreative()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && p.level().dimension() == WORLD && !p.isCreative()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Sleeper s = ASLEEP.get(p.getUUID());
        if (s == null) return;
        end(p, s);                                                            // they wake in the castle when they return
        p.getPersistentData().putLong(RESTED, Math.max(1, p.server.overworld().getGameTime()));
    }

    // ---- telling them ---------------------------------------------------------------------------------------------------------------
    private static void say(ServerPlayer p, Component text) {
        p.displayClientMessage(text, false);
    }

    private static void title(ServerPlayer p, String key) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(15, 60, 25));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(key + ".more").withColor(0x9fb0e0)));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable(key).withColor(0xcfd8f8)));
    }

    private static void subtitle(ServerPlayer p, Component text) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(8, 55, 20));
        p.connection.send(new ClientboundSetSubtitleTextPacket(text));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.empty()));
    }

    private static void sound(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        p.playNotifySound(sound, SoundSource.PLAYERS, volume, pitch);
    }
}
