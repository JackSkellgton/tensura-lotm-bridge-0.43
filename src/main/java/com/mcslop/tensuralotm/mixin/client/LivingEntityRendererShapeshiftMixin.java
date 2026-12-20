package com.mcslop.tensuralotm.mixin.client;

import com.mcslop.tensuralotm.client.ShapeshiftFix;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See {@link ShapeshiftFix}: vanilla-style mob disguises. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererShapeshiftMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"))
    private void tensuralotm$fixShapeshiftAge(LivingEntity entity, float yaw, float partialTick, PoseStack pose,
                                             MultiBufferSource buffers, int light, CallbackInfo ci) {
        ShapeshiftFix.beforeRender(entity);
    }
}
