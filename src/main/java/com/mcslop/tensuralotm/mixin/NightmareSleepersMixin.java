package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.MindLink;
import de.jakob.lotm.beyonders.abilities.darkness.NightmareAbility;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Who walks the dreams finds those whom Tensura put to sleep as well. */
@Mixin(value = NightmareAbility.class, remap = false)
public abstract class NightmareSleepersMixin {
    @Inject(method = "isDreaming", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$asleep(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && MindLink.sleeps(entity)) cir.setReturnValue(true);
    }
}
