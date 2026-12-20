package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.CreatureRanks;
import de.jakob.lotm.util.helper.subordinates.SubordinateUtils;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Nobody is made the servant of someone beneath them, whichever ability tries it. */
@Mixin(value = SubordinateUtils.class, remap = false)
public abstract class SubordinationMixin {
    @Inject(method = "turnEntityIntoSubordinate", at = @At("HEAD"), cancellable = true)
    private static void tensuralotm$tooProud(LivingEntity entity, LivingEntity controller, CallbackInfoReturnable<Boolean> cir) {
        if (CreatureRanks.above(entity, controller) && !SubordinateUtils.isSubordinateOf(entity, controller.getUUID())) cir.setReturnValue(false);
    }
}
