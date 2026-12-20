package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.TensuraLotm;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The palace above the gray fog, as the novel tells it: inside the Sefirah Castle every guest is wrapped in gray fog
 * that hides who they are - the others see only a blurred, fog-shrouded figure, and the host at the head of the table
 * is shrouded deepest of all - while the castle's master sees through the fog. The server tells each player in the
 * castle who its master is (client/CastleFog draws the fog).
 */
public final class CastleFogSync {
    public static final ResourceKey<Level> CASTLE = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("lotmcraft", "sefirah_castle"));

    /** Client side: entity id of the castle's master in the castle (-1: not there), and whether that is the viewer. */
    public static volatile int clientOwner = -1;
    public static volatile boolean clientViewerIsOwner;

    public record State(int ownerId, boolean viewerIsOwner) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(TensuraLotm.id("castle_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, State::ownerId, ByteBufCodecs.BOOL, State::viewerIsOwner, State::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Someone in the world whose crimson star shines in the fog. Only the castle's master learns whose it is. */
    public record Star(String name, int color, String note) {
        static final StreamCodec<FriendlyByteBuf, Star> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Star::name,
                ByteBufCodecs.INT, Star::color, ByteBufCodecs.STRING_UTF8, Star::note, Star::new);
    }

    /** What the fog shows: the master's Sequence (10 if no Beyonder, -1 for a guest), and the stars. */
    public record Sky(int sequence, java.util.List<Star> stars) implements CustomPacketPayload {
        public static final Type<Sky> TYPE = new Type<>(TensuraLotm.id("castle_sky"));
        public static final StreamCodec<FriendlyByteBuf, Sky> CODEC = StreamCodec.composite(ByteBufCodecs.INT, Sky::sequence,
                Star.CODEC.apply(ByteBufCodecs.list()), Sky::stars, Sky::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Whose chair is whose: the chair's number (0 to 19, as TarotClub counts them) and the pathway of who sits there. */
    public record Seat(int index, String pathway) {
        static final StreamCodec<FriendlyByteBuf, Seat> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Seat::index, ByteBufCodecs.STRING_UTF8, Seat::pathway, Seat::new);
    }

    public record Seats(java.util.List<Seat> seats) implements CustomPacketPayload {
        public static final Type<Seats> TYPE = new Type<>(TensuraLotm.id("castle_seats"));
        public static final StreamCodec<FriendlyByteBuf, Seats> CODEC = StreamCodec.composite(Seat.CODEC.apply(ByteBufCodecs.list()), Seats::seats, Seats::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static volatile java.util.List<Seat> clientSeats = java.util.List.of();

    /** The chairs that are taken by someone with a pathway: players at them, and members of the Tarot Club. */
    public static java.util.List<Seat> seats(ServerLevel castle) {
        var taken = new java.util.TreeMap<Integer, String>();
        for (var member : castle.getEntitiesOfClass(com.mcslop.tensuralotm.club.MemberEntity.class, new net.minecraft.world.phys.AABB(-24, -62, -12, 24, -48, 13), com.mcslop.tensuralotm.club.MemberEntity::seated)) {
            sit(taken, member);
        }
        for (ServerPlayer p : castle.players()) if (!p.isSpectator()) sit(taken, p);
        return taken.entrySet().stream().map(e -> new Seat(e.getKey(), e.getValue())).toList();
    }

    private static void sit(java.util.Map<Integer, String> taken, net.minecraft.world.entity.LivingEntity who) {
        if (!de.jakob.lotm.util.BeyonderData.isBeyonder(who)) return;
        for (int i = 0; i < 20; i++) {
            var at = com.mcslop.tensuralotm.club.TarotClub.seat(i);
            if (Math.abs(who.getX() - at.x) < 1.3 && Math.abs(who.getZ() - at.z) < 1.3 && Math.abs(who.getY() - at.y) < 2) taken.put(i, de.jakob.lotm.util.BeyonderData.getPathway(who));
        }
    }

    public static volatile Sky clientSky = new Sky(-1, java.util.List.of());

    /** The stars of everyone outside the castle, and (smaller, to the master alone) of their named followers. */
    public static Sky sky(ServerPlayer viewer) {
        boolean master = LordOfMysteries.ownsCastle(viewer);
        var stars = new java.util.ArrayList<Star>();
        for (ServerPlayer p : viewer.server.getPlayerList().getPlayers()) {
            if (p == viewer || p.isSpectator() || stars.size() >= 40) continue;
            boolean hidden = !master || CastleDivination.clarity(viewer, p) <= 0;
            boolean beyonder = !hidden && de.jakob.lotm.util.BeyonderData.isBeyonder(p);
            String note = hidden ? "" : (beyonder ? CastleDivination.pathwayName(de.jakob.lotm.util.BeyonderData.getPathway(p)) + " "
                    + de.jakob.lotm.util.BeyonderData.getSequence(p) + ", " : "") + CastleDivination.pretty(p.level().dimension().location());
            stars.add(new Star(hidden ? "" : p.getGameProfile().getName(), 0xff4038, note));
        }
        if (master) for (String name : Followers.names(viewer)) if (stars.size() < 60) stars.add(new Star(name, 0xff9a70, ""));
        if (master) for (var m : com.mcslop.tensuralotm.club.TarotClub.away(viewer)) {
            if (stars.size() < 60) stars.add(new Star(m.name, 0xffc860, CastleDivination.pathwayName(m.pathway) + " " + m.sequence));
        }
        return new Sky(!master ? -1 : de.jakob.lotm.util.BeyonderData.isBeyonder(viewer) ? de.jakob.lotm.util.BeyonderData.getSequence(viewer) : 10, stars);
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar(TensuraLotm.MODID).optional();
        r.playToClient(State.TYPE, State.CODEC, CastleFogSync::onState);
        r.playToClient(Seats.TYPE, Seats.CODEC, (seats, context) -> context.enqueueWork(() -> clientSeats = seats.seats()));
        r.playToClient(Sky.TYPE, Sky.CODEC, (sky, context) -> context.enqueueWork(() -> clientSky = sky));
    }

    private static void onState(State state, IPayloadContext context) {
        context.enqueueWork(() -> {
            clientOwner = state.ownerId();
            clientViewerIsOwner = state.viewerIsOwner();
        });
    }

    /** The castle's master among the players in the castle, or null. */
    public static ServerPlayer ownerIn(ServerLevel castle) {
        for (ServerPlayer p : castle.players()) if (LordOfMysteries.ownsCastle(p)) return p;
        return null;
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 0) return;
        ServerLevel castle = event.getServer().getLevel(CASTLE);
        if (castle == null || castle.players().isEmpty()) return;
        ServerPlayer owner = ownerIn(castle);
        Seats seats = new Seats(seats(castle));
        for (ServerPlayer viewer : castle.players()) {
            if (viewer.connection.hasChannel(Seats.TYPE)) PacketDistributor.sendToPlayer(viewer, seats);
            PacketDistributor.sendToPlayer(viewer, new State(owner == null ? -1 : owner.getId(), owner == viewer));
            if (viewer.connection.hasChannel(Sky.TYPE)) PacketDistributor.sendToPlayer(viewer, sky(viewer));
        }
    }

    private CastleFogSync() {}
}
