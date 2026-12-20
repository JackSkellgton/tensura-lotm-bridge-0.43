package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.CreatureRanks;
import com.mcslop.tensuralotm.link.DamageLadder;
import com.mcslop.tensuralotm.link.PathwayCounters;
import com.mcslop.tensuralotm.link.PierceLink;
import io.github.manasmods.tensura.entity.multipart.LivingMultipartHead;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Marks a strong Beyonder's damage with Tensura's bypass flags before any Tensura defence reads them. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityHurtMixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$pierce(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof LivingMultipartHead head && CreatureRanks.alreadyStruck(head, source)) {
            cir.setReturnValue(false);
            return;
        }
        PierceLink.nature(source);
        PierceLink.prepare((LivingEntity) (Object) this, source);
        PathwayCounters.prepare((LivingEntity) (Object) this, source);
    }

    @ModifyVariable(method = "hurt", at = @At("HEAD"), argsOnly = true)
    private float tensuralotm$ladder(float amount, DamageSource source) {
        return DamageLadder.scale((LivingEntity) (Object) this, source, amount * CreatureRanks.owed((LivingEntity) (Object) this));
    }
}
