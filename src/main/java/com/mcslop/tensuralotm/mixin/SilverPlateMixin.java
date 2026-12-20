package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.race.Transmigration;
import de.jakob.lotm.beyonders.sefirah.SefirahHandler;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Whoever the silver plate has led above the gray fog may own the castle on any pathway, and before walking one at all. */
@Mixin(value = SefirahHandler.class, remap = false)
public abstract class SilverPlateMixin {
    @Inject(method = "canOwnSefirot", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$boundByThePlate(ServerPlayer player, String sefirot, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && "sefirah_castle".equals(sefirot) && Transmigration.bound(player)) cir.setReturnValue(true);
    }
}
