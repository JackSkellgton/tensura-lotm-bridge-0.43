package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the greatest powers look like (client/PowerLooksRender draws it). The server says what is seen, where or on whom, for how long and
 * how far along it already is; saying it again changes nothing for those who see it, and lets whoever comes later see it too.
 */
public final class PowerLooks {
    private PowerLooks() {}

    public enum Kind {/** strings on somebody who is fooled */ FOOLED, /** threads to everyone in others; with nobody there, they hang round their owner */ THREAD,
        /** fog closes over a place, and when it parts the wish is true */ WISH, /** a breath of fog where something came or went: size is how wide */ MIST,
        /** warm lights that rise about somebody who was given life or luck */ BLESSED,
        /** a bank of fog that rolls out over the land as far as size, or in from there if that is below zero */ FOG_BANK,
        /** the Lord's maze of doors */ DOORS,
        /** nobody sees this one but those in others */ HIDDEN,
        /** a hall out of old times */ HALL, /** a curtain: those in others see through it */ REALM, /** a loop over the head of whoever walks in circles, for the one who laid the road */ PATH,
        /** the river of fate round somebody, and it has stopped */ JAMMED,
        /** pale selves behind somebody, one for every time history will still lie: size is how many */ TALES, /** where somebody was a moment ago */ AFTERIMAGES,
        /** only for the one it is on: the road that does not end. size is how often they went round */ LOOPED,
        /** the ground opens for the messenger of bones */ GRAVE, /** a spirit is drawn out of its body towards the first of others; size 1: for good */ SOUL,
        /** the world without colours under a dead sun */ PALE, /** black water round whoever is the end of everything; size is how far it reaches */ ENDPOINT,
        /** healing that came to nothing */ ENDED,
        /** the world gets this one wrong */ BUG, /** a blow that met only a shadow, or the first of others */ SKIPPED, /** an answer that goes to the first of others */ BORROWED,
        /** years that go to the first of others; size 1: grown old, -1: a child again */ YEARS,
        /** order rots round this one, as far as size */ ENTROPY, /** a law holds here, as far as size */ LAW, /** the Emperor is back */ RETURN,
        /** rage, or with size 1 the thread that says who it was */ INCITED, /** somebody comes down like a spear of fire */ DESCEND}

    private static final double SEEN_FROM = 160;

    /** @param entity whom it is on, or -1 for the place alone */
    public record Show(int kind, int entity, double x, double y, double z, int ticks, int age, float size, List<Integer> others) implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(TensuraLotm.id("power_look"));
        public static final StreamCodec<FriendlyByteBuf, Show> CODEC = CustomPacketPayload.codec(Show::write, Show::read);

        private void write(FriendlyByteBuf b) {
            b.writeVarInt(kind);
            b.writeInt(entity);
            b.writeDouble(x);
            b.writeDouble(y);
            b.writeDouble(z);
            b.writeVarInt(ticks);
            b.writeVarInt(age);
            b.writeFloat(size);
            b.writeCollection(others, FriendlyByteBuf::writeVarInt);
        }

        private static Show read(FriendlyByteBuf b) {
            return new Show(b.readVarInt(), b.readInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readVarInt(), b.readVarInt(), b.readFloat(), b.readList(FriendlyByteBuf::readVarInt));
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client side: what is seen now. {@code ground} is filled in by whoever draws it. */
    public record Shown(Kind kind, int entity, Vec3 at, float size, List<Integer> others, long since, long until, float[] ground) {}

    public static final Map<String, Shown> CLIENT = new ConcurrentHashMap<>();
    /** How many squares a look that lies on the ground has to a side. */
    public static final int GROUND = 24;

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(TensuraLotm.MODID).optional().playToClient(Show.TYPE, Show.CODEC, PowerLooks::onShow);
    }

    private static void onShow(Show show, IPayloadContext context) {
        context.enqueueWork(() -> take(show, context.player().level().getGameTime()));
    }

    public static void take(Show s, long now) {
        if (s.kind < 0 || s.kind >= Kind.values().length) return;
        Kind kind = Kind.values()[s.kind];
        String key = kind + ":" + s.entity + (s.entity >= 0 ? "" : ":" + (int) Math.floor(s.x) + ":" + (int) Math.floor(s.y) + ":" + (int) Math.floor(s.z));
        if (s.ticks <= 0) {
            CLIENT.remove(key);
            return;
        }
        Shown old = CLIENT.get(key);
        boolean goesOn = old != null && s.age > 0;
        CLIENT.put(key, new Shown(kind, s.entity, new Vec3(s.x, s.y, s.z), s.size, s.others, goesOn ? old.since : now - s.age, now + s.ticks,
                goesOn ? old.ground : new float[(GROUND + 1) * (GROUND + 1) + 1]));
    }

    private static void send(ServerLevel level, Show show) {
        if (!BridgeConfig.SIGNATURE_LOOKS.get()) return;
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(show.x, show.y, show.z) < SEEN_FROM * SEEN_FROM && p.connection.hasChannel(Show.TYPE)) PacketDistributor.sendToPlayer(p, show);
        }
    }

    public static void on(Entity e, Kind kind, int ticks, double size, Collection<? extends Entity> others) {
        if (e.level() instanceof ServerLevel level) send(level, new Show(kind.ordinal(), e.getId(), e.getX(), e.getY(), e.getZ(), ticks, 0, (float) size, others.stream().limit(64).map(Entity::getId).toList()));
    }

    public static void on(Entity e, Kind kind, int ticks, double size) {
        on(e, kind, ticks, size, List.of());
    }

    /** One that goes on: for those who came later. */
    static void again(Entity e, Kind kind, int ticks, int age, double size) {
        if (e.level() instanceof ServerLevel level) send(level, new Show(kind.ordinal(), e.getId(), e.getX(), e.getY(), e.getZ(), ticks, age, (float) size, List.of()));
    }

    /** Not a look but the lack of one: it is no matter of taste, so the switch for looks does not touch it. No ticks: seen again. */
    static void veil(Entity e, int ticks, List<Integer> sees) {
        if (!(e.level() instanceof ServerLevel level)) return;
        Show show = new Show(Kind.HIDDEN.ordinal(), e.getId(), e.getX(), e.getY(), e.getZ(), ticks, 0, 1, sees);
        for (ServerPlayer p : level.players()) if (p.connection.hasChannel(Show.TYPE)) PacketDistributor.sendToPlayer(p, show);
    }

    /** On the client: may this viewer not see that one? */
    public static boolean unseen(Entity e, Entity viewer) {
        if (CLIENT.isEmpty() || e == viewer) return false;
        Shown s = CLIENT.get(Kind.HIDDEN + ":" + e.getId());
        return s != null && s.until >= e.level().getGameTime() && !s.others.contains(viewer.getId()) || behindCurtain(e.position(), viewer);
    }

    /** On the client: is there a curtain between this place and this viewer? */
    public static boolean behindCurtain(Vec3 at, Entity viewer) {
        for (Shown s : CLIENT.values()) {
            if (s.kind == Kind.REALM && s.until >= viewer.level().getGameTime() && within(s, at) != within(s, viewer.position()) && !s.others.contains(viewer.getId())) return true;
        }
        return false;
    }

    private static boolean within(Shown s, Vec3 at) {
        return Math.abs(at.y - s.at.y) < s.size && at.subtract(s.at).horizontalDistanceSqr() < s.size * s.size;
    }

    /** More than a look, like {@link #veil}: what is behind it is hidden. */
    static void curtain(ServerLevel level, Vec3 at, int ticks, int age, double size, List<Integer> see) {
        Show show = new Show(Kind.REALM.ordinal(), -1, at.x, at.y, at.z, ticks, age, (float) size, see);
        for (ServerPlayer p : level.players()) if (p.connection.hasChannel(Show.TYPE)) PacketDistributor.sendToPlayer(p, show);
    }

    /** The endless path: the one who walks it is told by nothing but the road itself, the one who laid it sees who is on it. No ticks: over. */
    static void road(Entity e, ServerPlayer owner, int ticks, int age, int rounds) {
        if (e instanceof ServerPlayer p && p.connection != null && p.connection.hasChannel(Show.TYPE))
            PacketDistributor.sendToPlayer(p, new Show(Kind.LOOPED.ordinal(), e.getId(), e.getX(), e.getY(), e.getZ(), ticks, age, rounds, List.of()));
        if (owner != null && owner.connection != null && owner.connection.hasChannel(Show.TYPE) && BridgeConfig.SIGNATURE_LOOKS.get())
            PacketDistributor.sendToPlayer(owner, new Show(Kind.PATH.ordinal(), e.getId(), e.getX(), e.getY(), e.getZ(), ticks, age, rounds, List.of()));
    }

    /** Something came or went, and left nothing but fog. */
    public static void mist(ServerLevel level, Vec3 at, double size) {
        at(level, at, Kind.MIST, 26, 0, size);
    }

    public static void blessed(Entity e) {
        on(e, Kind.BLESSED, 44, 1);
    }

    /** The same, as big as somebody. */
    public static void mist(Entity e) {
        if (e.level() instanceof ServerLevel level) mist(level, e.getBoundingBox().getCenter(), Math.max(1, Math.max(e.getBbWidth(), e.getBbHeight() * 0.55)));
    }

    public static void at(ServerLevel level, Vec3 at, Kind kind, int ticks, int age, double size) {
        send(level, new Show(kind.ordinal(), -1, at.x, at.y, at.z, ticks, age, (float) size, List.of()));
    }
}
