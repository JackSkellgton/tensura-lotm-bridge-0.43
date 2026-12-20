package com.mcslop.tensuralotm.mixin.client;

import com.mcslop.tensuralotm.client.BorrowedFaces;
import com.mcslop.tensuralotm.link.PowerLooks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A marionette that wears its master's face is drawn as its master, whatever kind of creature and renderer it has. */
@Mixin(EntityRenderDispatcher.class)
public abstract class BorrowedFaceMixin {
    /** Whom an illusion hides is not drawn at all: no body, no armour, no name, no shadow. */
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$unseen(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        Entity viewer = Minecraft.getInstance().player;
        if (viewer != null && !viewer.isSpectator() && PowerLooks.unseen(entity, viewer)) cir.setReturnValue(false);
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void tensuralotm$borrowedFace(Entity entity, double x, double y, double z, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        Entity instead = BorrowedFaces.of(entity);
        if (instead == null) return;
        ci.cancel();
        ((EntityRenderDispatcher) (Object) this).render(instead, x, y, z, yaw, partial, pose, buffers, light);
    }
}
