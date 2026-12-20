package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.TurnedPowers;
import de.jakob.lotm.beyonders.abilities.abyss.passives.DevilBloodlines.DevilBloodlineAbilites.Phantom.PhantomDetectionUtil;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Spirit vision passes over whoever hides behind Tensura's Falsifier. */
@Mixin(value = PhantomDetectionUtil.class, remap = false)
public abstract class SpiritVisionFalsifierMixin {
    @Inject(method = "isHiddenFromSpiritVision", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$falsified(LivingEntity viewer, LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && TurnedPowers.deceives(target, viewer)) cir.setReturnValue(true);
    }
}
