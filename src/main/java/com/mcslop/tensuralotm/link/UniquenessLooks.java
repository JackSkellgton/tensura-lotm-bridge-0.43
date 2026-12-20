package com.mcslop.tensuralotm.link;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.attachments.ModAttachments;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which players show a Uniqueness on them (UniquenessLayer draws it). LOTMCraft only tells a player about their own
 * Uniqueness, so the bridge tells everyone who can see the holder. A holder can conceal it (the Uniqueness skill's third
 * mode): "Manifest" shows the relic, "Conceal" hides it, as an accommodated Uniqueness may be shown or hidden at will.
 */
public final class UniquenessLooks {
    public static final String CONCEALED_TAG = "tensuralotm_uniqueness_concealed";
    /** Client side: entity id -> pathway of the Uniqueness it shows. */
    public static final Map<Integer, String> SHOWN = new ConcurrentHashMap<>();
    private static final Map<UUID, String> LAST_SENT = new ConcurrentHashMap<>();

    public record Look(int entityId, String pathway) implements CustomPacketPayload {
        public static final Type<Look> TYPE = new Type<>(TensuraLotm.id("uniqueness_look"));
        public static final StreamCodec<FriendlyByteBuf, Look> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Look::entityId, ByteBufCodecs.STRING_UTF8, Look::pathway, Look::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(TensuraLotm.MODID).optional().playToClient(Look.TYPE, Look.CODEC, UniquenessLooks::onLook);
    }

    private static void onLook(Look look, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (look.pathway().isEmpty()) SHOWN.remove(look.entityId());
            else SHOWN.put(look.entityId(), look.pathway());
        });
    }

    /**
     * The pathway whose relic this player shows, or "" (none held, or concealed); "lord_of_mysteries" for whoever holds
     * the Fool's, the Error's and the Door's at once (coat, gloves and cane together).
     */
    public static String shown(ServerPlayer p) {
        if (!p.hasData(ModAttachments.UNIQUENESS_COMPONENT) || p.getPersistentData().getBoolean(CONCEALED_TAG)) return "";
        if (LordOfMysteries.PATHWAYS.stream().allMatch(w -> LordOfMysteries.holds(p, w))) return "lord_of_mysteries";
        String pathway = LordOfMysteries.recorded(p);
        if (pathway.isEmpty()) pathway = LordOfMysteries.accommodated(p).stream().findFirst().orElse("");
        return UniquenessSkill.PATHWAYS.contains(pathway) ? pathway : "";
    }

    public static void update(ServerPlayer p) {
        String now = shown(p);
        String before = LAST_SENT.put(p.getUUID(), now);
        if (!now.equals(before == null ? "" : before)) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Look(p.getId(), now));
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % 10 == 0) update(p);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer holder && event.getEntity() instanceof ServerPlayer viewer) {
            String now = shown(holder);
            if (!now.isEmpty()) PacketDistributor.sendToPlayer(viewer, new Look(holder.getId(), now));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        LAST_SENT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        LAST_SENT.remove(event.getEntity().getUUID()); // new entity id
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        LAST_SENT.remove(event.getEntity().getUUID());
    }

    private UniquenessLooks() {}
}
