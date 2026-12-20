package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.TurnedPowers;
import com.mojang.datafixers.util.Pair;
import io.github.manasmods.tensura.ability.skill.unique.ReverserSkill;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Reverser knows Tensura's and the game's own effects. Here it learns LOTMCraft's. */
@Mixin(value = ReverserSkill.class, remap = false)
public abstract class ReverserEffectsMixin {
    @Inject(method = "getReversedDebuff", at = @At("RETURN"), cancellable = true)
    private void tensuralotm$curse(Holder<MobEffect> effect, CallbackInfoReturnable<Pair<Holder<MobEffect>, Float>> cir) {
        if (cir.getReturnValue() == null) cir.setReturnValue(TurnedPowers.blessingFor(effect));
    }

    @Inject(method = "getReversedBuff", at = @At("RETURN"), cancellable = true)
    private void tensuralotm$blessing(Holder<MobEffect> effect, CallbackInfoReturnable<Pair<Holder<MobEffect>, Float>> cir) {
        if (cir.getReturnValue() == null) cir.setReturnValue(TurnedPowers.curseFor(effect));
    }
}
