package com.mcslop.tensuralotm.compat;

import com.Maul.lotmmi.item.custom.CreepingHungerItem;
import com.Maul.lotmmi.network.packets.toClient.SyncItemIntrospectPacket;
import com.mcslop.tensuralotm.TensuraLotm;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Creeping Hunger's introspect screen: move a held soul into the reserve with a button (LOTM Mystical Item only had the
 * /creepinghunger reserve command). Registered only when LOTM Mystical Item is installed.
 */
public record ReserveSoulPacket(boolean mainHand, int slot) implements CustomPacketPayload {
    public static final Type<ReserveSoulPacket> TYPE = new Type<>(TensuraLotm.id("reserve_soul"));
    public static final StreamCodec<FriendlyByteBuf, ReserveSoulPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, ReserveSoulPacket::mainHand,
            ByteBufCodecs.VAR_INT, ReserveSoulPacket::slot,
            ReserveSoulPacket::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(TensuraLotm.MODID).optional().playToServer(TYPE, STREAM_CODEC, ReserveSoulPacket::handle);
    }

    private static void handle(ReserveSoulPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            ItemStack glove = player.getItemInHand(packet.mainHand() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
            if (!(glove.getItem() instanceof CreepingHungerItem)) return;
            CreepingHungerItem.moveToReserve(player, glove, packet.slot());
            SyncItemIntrospectPacket.sendTo(player, glove);
        });
    }
}
