package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.FoolAbilities;
import de.jakob.lotm.beyonders.abilities.core.PassiveAbility;
import de.jakob.lotm.beyonders.abilities.core.PassiveAbilityHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;

/** What a Fool does without a thought: breathing under water, slipping out of bonds, a paper figurine that takes the harm. */
@Mixin(value = PassiveAbilityHandler.class, remap = false)
public abstract class PassiveHandlerMixin {
    @Shadow
    public static HashSet<PassiveAbility> passiveAbilities;

    @Inject(method = "registerPassiveAbility", at = @At("RETURN"))
    private static void tensuralotm$water(CallbackInfo ci) {
        passiveAbilities.addAll(java.util.List.of(new FoolAbilities.Water(), new FoolAbilities.Softening(), new FoolAbilities.Scapegoat()));
    }
}
