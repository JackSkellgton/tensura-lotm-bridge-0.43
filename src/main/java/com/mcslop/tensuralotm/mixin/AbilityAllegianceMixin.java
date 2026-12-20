package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.Allegiance;
import de.jakob.lotm.util.helper.AbilityUtil;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every ability of LOTMCraft asks this before it strikes: it spares those named, summoned or tamed in Tensura. */
@Mixin(value = AbilityUtil.class, remap = false)
public abstract class AbilityAllegianceMixin {
    @Inject(method = "mayDamage", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$sameSide(LivingEntity source, LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && source != null && target != null && Allegiance.spares(source, target)) cir.setReturnValue(false);
    }
}
