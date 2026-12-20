package com.mcslop.tensuralotm.mixin.client;

import com.mcslop.tensuralotm.client.ShapeshiftFix;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See {@link ShapeshiftFix}: GeckoLib mob disguises (all Tensura mobs). */
@Pseudo
@Mixin(targets = "software.bernie.geckolib.renderer.GeoEntityRenderer", remap = false)
public abstract class GeoEntityRendererShapeshiftMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), require = 0)
    private void tensuralotm$fixShapeshiftAge(Entity entity, float yaw, float partialTick, PoseStack pose,
                                             MultiBufferSource buffers, int light, CallbackInfo ci) {
        ShapeshiftFix.beforeRender(entity);
    }
}
