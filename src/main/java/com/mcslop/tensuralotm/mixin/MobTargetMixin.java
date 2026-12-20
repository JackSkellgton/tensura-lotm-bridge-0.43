package com.mcslop.tensuralotm.mixin;

import com.mcslop.tensuralotm.link.MarionetteLink;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tensura's creatures fight whoever their brain remembers, and look at the target everybody else sets only when it
 * remembers nobody. So LOTMCraft's orders ("that one", "stop") never reached them. Now the brain is told as well.
 */
@Mixin(Mob.class)
public abstract class MobTargetMixin {
    @Shadow
    @Nullable
    private LivingEntity target;
    @Unique
    @Nullable
    private LivingEntity tensuralotm$before;

    @Inject(method = "setTarget", at = @At("HEAD"))
    private void tensuralotm$remember(@Nullable LivingEntity wanted, CallbackInfo ci) {
        tensuralotm$before = target;
    }

    @Inject(method = "setTarget", at = @At("TAIL"))
    private void tensuralotm$tell(@Nullable LivingEntity wanted, CallbackInfo ci) {
        boolean refused = target == tensuralotm$before && wanted != target;              // somebody cancelled the change
        tensuralotm$before = null;
        if (!refused) MarionetteLink.tellBrain((Mob) (Object) this, target);
    }
}
