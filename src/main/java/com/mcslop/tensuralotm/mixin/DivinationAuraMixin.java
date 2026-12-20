package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.CastleAura;
import de.jakob.lotm.util.helper.DivinationUtil;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A thing with the Sefirah Castle's aura sharpens its carrier's divination and hides them from others', as Klein's coins did; so does the castle itself. */
@Mixin(value = DivinationUtil.class, remap = false)
public abstract class DivinationAuraMixin {
    @Inject(method = "getDivinationPower", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$sharper(ServerPlayer player, CallbackInfoReturnable<Integer> cir) {
        int bonus = CastleAura.divination(player) + CastleAura.aboveTheFog(player, true);
        if (bonus > 0) cir.setReturnValue(cir.getReturnValue() + bonus);
    }

    @Inject(method = "getConcealmentPower", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$hidden(ServerPlayer player, CallbackInfoReturnable<Integer> cir) {
        int bonus = CastleAura.concealment(player) + CastleAura.aboveTheFog(player, false) + com.mcslop.tensuralotm.link.TurnedPowers.concealment(player);
        if (bonus > 0) cir.setReturnValue(cir.getReturnValue() + bonus);
    }
}
