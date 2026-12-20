package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.FoolTales;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The addon Nightmare's slowed time. Without that addon this does nothing. */
@Pseudo
@Mixin(targets = "com.github.hvnbael.trnightmare.handler.CadenceTimeTickHandler", remap = false)
public abstract class NightmareTimeSlowMixin {
    @Inject(method = "applyTimeSlowMovementPre", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tensuralotm$fooled(LivingEntity entity, CallbackInfo ci) {
        if (FoolTales.outOfTime(entity)) ci.cancel();
    }
}
