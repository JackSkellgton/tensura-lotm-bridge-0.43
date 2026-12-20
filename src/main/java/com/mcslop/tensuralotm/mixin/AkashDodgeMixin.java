package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.PathwayCounters;
import com.mcslop.tensuralotm.link.PierceLink;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Akash's dodge, like the otherworlder bosses': a strong enough Beyonder's hits are not dodged. */
@Mixin(targets = "io.github.manasmods.tensura.entity.monster.AkashEntity", remap = false)
public abstract class AkashDodgeMixin {
    @Inject(method = "shouldDodge(Lnet/minecraft/world/damagesource/DamageSource;F)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void tensuralotm$noDodge(DamageSource source, float damage, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        PathwayCounters.prepare(self, source); // bosses dodge before LivingEntity.hurt runs: steal / mark the hit first
        if (PierceLink.pierce(source, self) >= PierceLink.DODGE_BYPASS || PathwayCounters.ignoresDodge(source, self)) cir.setReturnValue(false);
    }
}
