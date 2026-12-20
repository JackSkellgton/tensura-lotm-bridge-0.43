package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.PierceLink;
import de.jakob.lotm.beyonders.abilities.twilight_giant.ArsenalOfDawnAbility;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The weapons of dawn know Tensura's daemons and undead for what they are. */
@Mixin(value = ArsenalOfDawnAbility.class, remap = false)
public abstract class DawnEvilMixin {
    @Inject(method = "isEvil", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$daemons(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && PierceLink.isTensuraEvil(entity)) cir.setReturnValue(true);
    }
}
