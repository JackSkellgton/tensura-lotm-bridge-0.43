package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.FoolTales;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

/** The addon Nightmare asks here whom its time stops spare. Without that addon this does nothing. */
@Pseudo
@Mixin(targets = "com.github.hvnbael.trnightmare.compat.SpacetimeDominationBypass", remap = false)
public abstract class NightmareTimeStopMixin {
    @Inject(method = "isTimeStopImmune", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tensuralotm$fooled(LivingEntity entity, UUID caster, CallbackInfoReturnable<Boolean> cir) {
        if (FoolTales.outOfTime(entity)) cir.setReturnValue(true);
    }
}
