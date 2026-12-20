package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.skill.LotmPassiveSkill;
import de.jakob.lotm.beyonders.abilities.core.PassiveAbility;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A LOTM passive switched off in Tensura's skill menu is not applied (see LotmPassiveSkill). */
@Mixin(value = PassiveAbility.class, remap = false)
public abstract class PassiveAbilityMixin {
    @Shadow
    public abstract String getId();

    @Inject(method = "shouldApplyTo", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$switchedOff(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (LotmPassiveSkill.isSwitchedOff(entity, getId())) cir.setReturnValue(false);
    }
}
