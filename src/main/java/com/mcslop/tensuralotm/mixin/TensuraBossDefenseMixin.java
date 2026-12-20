package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.PathwayCounters;
import com.mcslop.tensuralotm.link.PierceLink;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tensura's otherworlder bosses (Hinata, Gazel, Mai) dodge hits and Hinata's first phase hides behind a
 * dimensional fault field that only spatial "severance" damage passes. A strong enough Beyonder's attacks
 * are not dodged, and an angel's go straight through the fault field.
 */
@Mixin(targets = {
        "io.github.manasmods.tensura.entity.human.HinataSakaguchiEntity",
        "io.github.manasmods.tensura.entity.human.GazelDwargoEntity",
        "io.github.manasmods.tensura.entity.human.MaiFurukiEntity"
}, remap = false)
public abstract class TensuraBossDefenseMixin {
    @Inject(method = "shouldDodge(Lnet/minecraft/world/damagesource/DamageSource;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void tensuralotm$noDodge(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        PathwayCounters.prepare(self, source); // bosses dodge before LivingEntity.hurt runs: steal / mark the hit first
        if (PierceLink.pierce(source, self) >= PierceLink.DODGE_BYPASS || PathwayCounters.ignoresDodge(source, self)) cir.setReturnValue(false);
    }

    @Inject(method = "canActivateFaultField(Lnet/minecraft/world/damagesource/DamageSource;)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void tensuralotm$throughFaultField(DamageSource source, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        PathwayCounters.prepare(self, source); // Hinata checks her fault field first of all
        if (PierceLink.pierce(source, self) >= PierceLink.ANGEL || PathwayCounters.ignoresFaultField(source, self)) cir.setReturnValue(false);
    }
}
