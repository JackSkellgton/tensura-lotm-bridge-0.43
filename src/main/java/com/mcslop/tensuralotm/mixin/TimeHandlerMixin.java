package com.mcslop.tensuralotm.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mcslop.tensuralotm.link.FoolTales;
import de.jakob.lotm.beyonders.abilities.error.handler.TimeHandler;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The stone clock leeches nothing from a Fool who fooled time, and time turned back leaves them where they are. */
@Mixin(TimeHandler.class)
public abstract class TimeHandlerMixin {
    @WrapOperation(method = "tickClock", at = @At(value = "INVOKE",
            target = "Lde/jakob/lotm/util/helper/AbilityUtil;isTargetSignificantlyStronger(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private static boolean tensuralotm$notLeeched(LivingEntity owner, LivingEntity entity, Operation<Boolean> original) {
        return FoolTales.outOfTime(entity) || original.call(owner, entity);
    }

    @WrapOperation(method = "tickRecording", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isAlive()Z"))
    private static boolean tensuralotm$notTurnedBack(LivingEntity entity, Operation<Boolean> original) {
        return original.call(entity) && !FoolTales.outOfTime(entity);
    }
}
