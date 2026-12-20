package com.mcslop.tensuralotm.mixin.client;

import com.mcslop.tensuralotm.link.PowerLooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A fight behind the Fool's curtain of mysteries must not show itself by its sparks. */
@Mixin(ParticleEngine.class)
public abstract class CurtainParticlesMixin {
    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$behindTheCurtain(Particle particle, CallbackInfo ci) {
        if (PowerLooks.CLIENT.isEmpty()) return;
        var viewer = Minecraft.getInstance().player;
        if (viewer != null && PowerLooks.behindCurtain(particle.getBoundingBox().getCenter(), viewer)) ci.cancel();
    }
}
