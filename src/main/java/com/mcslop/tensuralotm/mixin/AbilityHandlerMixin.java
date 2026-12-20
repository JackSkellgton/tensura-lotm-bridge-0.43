package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.FoolingForms;
import de.jakob.lotm.beyonders.abilities.core.Ability;
import de.jakob.lotm.beyonders.abilities.core.AbilityHandler;
import de.jakob.lotm.beyonders.abilities.fool.FoolingAbility;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;

/** LOTMCraft's Fooling has a single form. Under the same id there are five now, and the first of them is LOTMCraft's own. */
@Mixin(value = AbilityHandler.class, remap = false)
public abstract class AbilityHandlerMixin {
    @Shadow
    @Final
    private HashSet<Ability> abilities;

    @Inject(method = "registerAbilities", at = @At("RETURN"))
    private void tensuralotm$forms(CallbackInfo ci) {
        com.mcslop.tensuralotm.link.FoolAbilities.arrange(abilities);
        com.mcslop.tensuralotm.link.PathAbilities.arrange(abilities);
        FoolingAbility plain = null;
        for (Ability a : abilities) if (a instanceof FoolingAbility f) plain = f;
        if (plain == null) return;
        abilities.remove(plain);
        abilities.add(new FoolingForms(plain));
    }
}
