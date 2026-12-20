package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.Allegiance;
import io.github.manasmods.tensura.util.SubordinateHelper;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The same for Tensura's own question, which looks only at its own subordinates. */
@Mixin(value = SubordinateHelper.class, remap = false)
public abstract class SubordinateAllegianceMixin {
    @Inject(method = "isSubordinate(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$follows(LivingEntity owner, LivingEntity sub, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && owner != sub && owner.getUUID().equals(Allegiance.followed(sub))) cir.setReturnValue(true);
    }

    @Inject(method = "isAlly", at = @At("RETURN"), cancellable = true)
    private static void tensuralotm$sameSide(LivingEntity entity, LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && Allegiance.sameSide(entity, target)) cir.setReturnValue(true);
    }
}
