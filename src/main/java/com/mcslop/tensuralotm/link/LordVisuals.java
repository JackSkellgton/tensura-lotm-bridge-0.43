package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.TensuraLotm;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Lord of Mysteries made visible. Two scenes the clients draw (client/LordManifestation):
 *  - MANIFEST: Embodiment of the Sefirah Castle in battle - a towering bluish-black Door of Light rises behind the Lord
 *    and fragments of it circle them as starlit shards;
 *  - THRONE: the Lord seated in the Sefirah Castle - the Door stands behind the head of the table, so the guests see
 *    who sits there.
 * The server keeps who is shown and repeats it every half second to the players in the same dimension (so that those
 * who arrive later see it too).
 */
public final class LordVisuals {
    public static final byte MANIFEST = 0, THRONE = 1;
    /** Server side: whose manifestation is shown, until which game time. */
    private static final Map<UUID, Long> MANIFESTING = new ConcurrentHashMap<>();
    /** Client side: entity id -> shown scene. */
    public static final Map<Integer, Shown> CLIENT = new ConcurrentHashMap<>();

    public record Shown(byte style, long until, long since) {}

    public record Show(int entityId, byte style, int ticks) implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(TensuraLotm.id("lord_visual"));
        public static final StreamCodec<FriendlyByteBuf, Show> CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, Show::entityId, ByteBufCodecs.BYTE, Show::style, ByteBufCodecs.INT, Show::ticks, Show::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(TensuraLotm.MODID).optional().playToClient(Show.TYPE, Show.CODEC, LordVisuals::onShow);
    }

    private static void onShow(Show show, IPayloadContext context) {
        context.enqueueWork(() -> {
            long now = context.player().level().getGameTime();
            Shown old = CLIENT.get(show.entityId());
            long since = old != null && old.style() == show.style() && old.until() >= now ? old.since() : now;
            if (show.ticks() <= 0) CLIENT.remove(show.entityId());
            else CLIENT.put(show.entityId(), new Shown(show.style(), now + show.ticks(), since));
        });
    }

    /** Shows the Embodiment of the Sefirah Castle around the Lord for {@code ticks}. */
    public static void manifest(ServerPlayer p, int ticks) {
        MANIFESTING.put(p.getUUID(), p.serverLevel().getGameTime() + ticks);
        PacketDistributor.sendToPlayersInDimension(p.serverLevel(), new Show(p.getId(), MANIFEST, ticks));
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 10 != 0) return;
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) {
            ServerLevel level = p.serverLevel();
            long until = MANIFESTING.getOrDefault(p.getUUID(), 0L);
            if (until > level.getGameTime()) {
                PacketDistributor.sendToPlayersInDimension(level, new Show(p.getId(), MANIFEST, (int) (until - level.getGameTime())));
            } else {
                MANIFESTING.remove(p.getUUID());
                if (level.dimension() == CastleFogSync.CASTLE && LordOfMysteries.isLord(p) && LordOfMysteries.ownsCastle(p)) {
                    PacketDistributor.sendToPlayersInDimension(level, new Show(p.getId(), THRONE, 30));
                }
            }
        }
    }

    private LordVisuals() {}
}
