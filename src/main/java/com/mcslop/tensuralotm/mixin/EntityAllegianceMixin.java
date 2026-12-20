package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.Allegiance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tensura's skills spare whoever "is allied": marionettes, LOTMCraft's subordinates and allies are, from now on. */
@Mixin(Entity.class)
public abstract class EntityAllegianceMixin {
    @Inject(method = "isAlliedTo(Lnet/minecraft/world/entity/Entity;)Z", at = @At("RETURN"), cancellable = true)
    private void tensuralotm$sameSide(Entity other, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && other instanceof LivingEntity b && (Object) this instanceof LivingEntity a && Allegiance.sameSide(a, b)) cir.setReturnValue(true);
    }
}
