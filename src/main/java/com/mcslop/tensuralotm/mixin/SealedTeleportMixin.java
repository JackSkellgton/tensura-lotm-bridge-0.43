package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.skill.LordOfMysteriesSkill;
import io.github.manasmods.tensura.entity.template.subclass.ITeleportation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Tensura's creatures step through space without telling anybody. Not while the Lord of Mysteries holds it shut. */
@Mixin(ITeleportation.class)
public interface SealedTeleportMixin {
    @Inject(method = "randomTeleport(Lnet/minecraft/world/entity/LivingEntity;DDDZ)Z", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$sealed(LivingEntity entity, double x, double y, double z, boolean broadcast, CallbackInfoReturnable<Boolean> cir) {
        if (LordOfMysteriesSkill.spaceShut(entity)) cir.setReturnValue(false);
    }
}
