package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.skill.AbilityCast;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Abilities that check and spend spirituality on their own find a non-Beyonder caster's magicules there (AbilityCast). */
@Mixin(value = BeyonderData.class, remap = false)
public abstract class LentSpiritualityMixin {
    @Inject(method = "getSpirituality", at = @At("HEAD"), cancellable = true)
    private static void tensuralotm$magicules(LivingEntity entity, CallbackInfoReturnable<Float> cir) {
        float lent = AbilityCast.lentSpirituality(entity);
        if (lent >= 0) cir.setReturnValue(lent);
    }

    @Inject(method = "reduceSpirituality", at = @At("HEAD"), cancellable = true)
    private static void tensuralotm$payInMagicules(LivingEntity entity, float amount, CallbackInfo ci) {
        if (AbilityCast.spendLent(entity, amount * BeyonderData.getSpiritualityCostMultiplier())) ci.cancel();
    }
}
