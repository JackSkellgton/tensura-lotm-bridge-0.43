package com.mcslop.tensuralotm.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mcslop.tensuralotm.link.CreatureRanks;
import io.github.manasmods.tensura.entity.multipart.EvilCentipedeBody;
import io.github.manasmods.tensura.entity.multipart.LivingMultipartBody;
import io.github.manasmods.tensura.entity.multipart.TempestSerpentBody;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;

/** Every coil hands its damage to the head, so one wave of fire over ten coils burned ten times. It burns once. */
@Mixin(value = {LivingMultipartBody.class, EvilCentipedeBody.class, TempestSerpentBody.class}, remap = false)
public abstract class MultipartHurtMixin {
    @WrapMethod(method = "hurt")
    private boolean tensuralotm$once(DamageSource source, float damage, Operation<Boolean> original) {
        if (CreatureRanks.alreadyStruck((LivingMultipartBody) (Object) this, source)) return false;
        CreatureRanks.passing(true);
        try {
            return original.call(source, damage);
        } finally {
            CreatureRanks.passing(false);
        }
    }
}
