package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.PierceLink;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.tensura.ability.skill.resist.PhysicalAttackNullification;
import io.github.manasmods.tensura.ability.skill.resist.PhysicalAttackResistance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** LOTMCraft's blows pass armour, and Tensura took that for "not physical". Those who resist blows resist these too. */
@Mixin(value = {PhysicalAttackResistance.class, PhysicalAttackNullification.class}, remap = false)
public abstract class PhysicalResistMixin {
    @Inject(method = "isDamageResisted", at = @At("RETURN"), cancellable = true)
    private void tensuralotm$blows(LivingEntity entity, DamageSource source, ManasSkillInstance instance, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && PierceLink.isBeyonderBlow(source)) cir.setReturnValue(true);
    }
}
