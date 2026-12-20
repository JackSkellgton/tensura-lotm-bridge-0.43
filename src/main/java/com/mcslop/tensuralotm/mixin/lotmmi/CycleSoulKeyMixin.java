package com.mcslop.tensuralotm.mixin.lotmmi;

import com.Maul.lotmmi.item.custom.CreepingHungerItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * LOTM Mystical Item's soul-cycle keys only reacted while holding the Awakened Creeping Hunger, though the ordinary one
 * holds several souls too: now either glove can cycle its souls (server side: CycleSoulPacketMixin).
 */
@Mixin(targets = "com.Maul.lotmmi.client.ClientEvents", remap = false)
public abstract class CycleSoulKeyMixin {
    @Shadow
    private static InteractionHand findHeldItem(Player player, Class<?> itemClass) {
        throw new AssertionError();
    }

    @Redirect(method = "handleCycleKey", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/Maul/lotmmi/client/ClientEvents;findHeldItem(Lnet/minecraft/world/entity/player/Player;Ljava/lang/Class;)Lnet/minecraft/world/InteractionHand;"))
    private static InteractionHand tensuralotm$anyGlove(Player player, Class<?> itemClass) {
        return findHeldItem(player, CreepingHungerItem.class);
    }
}
