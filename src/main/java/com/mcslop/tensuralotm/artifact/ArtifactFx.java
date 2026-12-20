package com.mcslop.tensuralotm.artifact;

import com.mcslop.tensuralotm.TensuraLotm;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What the artifacts of the Nighthawks look like at work (client/ArtifactFxRender draws it): the server says who shows what and for
 * how long, and says it again every second while it lasts, so that whoever comes later sees it too.
 */
public final class ArtifactFx {
    private ArtifactFx() {}

    /** The Sun Emblem's light, something being stolen, the night out of the box, and the night of a given heart. */
    public enum Kind {EMBLEM, THEFT, NIGHT, HEART, /** the Blood Vessel Thief on an arm: size 1 is the left one */ WORN,
        /** the Antigonus Puppet's threads on whoever it has */ STRINGS, /** somebody looks into the Spirit Medium's Mirror */ GLANCE, /** pale hands out of the ground */ HANDS}

    private static final double SEEN_FROM = 112;

    /** @param others who it is about: the one robbed, or everyone the threads hold */
    public record Show(int entity, int kind, int ticks, float size, List<Integer> others) implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(TensuraLotm.id("artifact_fx"));
        public static final StreamCodec<FriendlyByteBuf, Show> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Show::entity, ByteBufCodecs.VAR_INT, Show::kind, ByteBufCodecs.VAR_INT, Show::ticks, ByteBufCodecs.FLOAT, Show::size,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(64)), Show::others, Show::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client side: what is shown now. */
    public record Shown(int entity, Kind kind, float size, List<Integer> others, long since, long until) {}

    public static final Map<String, Shown> CLIENT = new ConcurrentHashMap<>();

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(TensuraLotm.MODID).optional().playToClient(Show.TYPE, Show.CODEC, ArtifactFx::onShow);
    }

    private static void onShow(Show show, IPayloadContext context) {
        context.enqueueWork(() -> take(show, context.player().level().getGameTime()));
    }

    /** Something already shown goes on where it was. */
    public static void take(Show show, long now) {
        if (show.kind() < 0 || show.kind() >= Kind.values().length) return;
        Kind kind = Kind.values()[show.kind()];
        String key = kind + ":" + show.entity();
        if (show.ticks() <= 0) {
            CLIENT.remove(key);
            return;
        }
        Shown old = CLIENT.get(key);
        boolean goesOn = kind != Kind.THEFT && kind != Kind.GLANCE && old != null && old.until() >= now;
        CLIENT.put(key, new Shown(show.entity(), kind, show.size(), show.others(), goesOn ? old.since() : now, now + show.ticks()));
    }

    static void show(Entity on, Kind kind, int ticks, double size, Collection<? extends Entity> others) {
        if (!(on.level() instanceof ServerLevel level)) return;
        Show show = new Show(on.getId(), kind.ordinal(), ticks, (float) size, others.stream().limit(64).map(Entity::getId).toList());
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(on) < SEEN_FROM * SEEN_FROM && p.connection.hasChannel(Show.TYPE)) PacketDistributor.sendToPlayer(p, show);
        }
    }

    static void end(Entity on, Kind kind) {
        show(on, kind, 0, 0, List.of());
    }
}
