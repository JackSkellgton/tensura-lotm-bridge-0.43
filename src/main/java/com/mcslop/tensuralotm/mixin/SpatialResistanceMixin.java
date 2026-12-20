package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.PathwayCounters;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.tensura.ability.skill.resist.SpatialAttackNullification;
import io.github.manasmods.tensura.ability.skill.resist.SpatialAttackResistance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Door's space authority: a Door Beyonder's space is not something Spatial Attack Resistance/Nullification can stop. */
@Mixin(value = {SpatialAttackNullification.class, SpatialAttackResistance.class}, remap = false)
public abstract class SpatialResistanceMixin {
    @Inject(method = "isDamageResisted", at = @At("HEAD"), cancellable = true, require = 1)
    private void tensuralotm$doorSpace(LivingEntity entity, DamageSource source, ManasSkillInstance instance, CallbackInfoReturnable<Boolean> cir) {
        if (PathwayCounters.isDoorSpace(source, entity)) cir.setReturnValue(false);
    }
}
