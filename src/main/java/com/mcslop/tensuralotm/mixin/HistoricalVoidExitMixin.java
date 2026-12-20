package com.mcslop.tensuralotm.mixin;

import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.ToggleAbility;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Miracle of Resurrection hides you in the Historical Void and seals your abilities for 10 minutes, which also
 * stopped you from switching Historical Void Hiding off: you were stuck there. Leaving is always allowed now.
 */
@Mixin(value = Ability.class, remap = false)
public abstract class HistoricalVoidExitMixin {
    @Inject(method = "canUse(Lnet/minecraft/world/entity/LivingEntity;ZZZ)Z", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$alwaysLeaveTheVoid(LivingEntity entity, boolean hasToHaveAbility, boolean consume, boolean copied,
                                               CallbackInfoReturnable<Boolean> cir) {
        Ability self = (Ability) (Object) this;
        if ("historical_void_hiding_ability".equals(self.getId()) && self instanceof ToggleAbility toggle
                && toggle.isActiveForEntity(entity)) {
            cir.setReturnValue(true);
        }
    }
}
