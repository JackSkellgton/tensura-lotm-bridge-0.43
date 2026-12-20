package com.mcslop.tensuralotm.mixin.lotmmi;

import com.Maul.lotmmi.item.custom.CreepingHungerItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The server half of CycleSoulKeyMixin: cycling souls works with the ordinary Creeping Hunger too. */
@Mixin(targets = "com.Maul.lotmmi.network.packets.toServer.CycleSoulPacket", remap = false)
public abstract class CycleSoulPacketMixin {
    @Inject(method = "findAwakenedGlove", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tensuralotm$anyGlove(ServerPlayer player, CallbackInfoReturnable<ItemStack> cir) {
        ItemStack main = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (main.getItem() instanceof CreepingHungerItem) {
            cir.setReturnValue(main);
            return;
        }
        ItemStack off = player.getItemInHand(InteractionHand.OFF_HAND);
        cir.setReturnValue(off.getItem() instanceof CreepingHungerItem ? off : ItemStack.EMPTY);
    }
}
