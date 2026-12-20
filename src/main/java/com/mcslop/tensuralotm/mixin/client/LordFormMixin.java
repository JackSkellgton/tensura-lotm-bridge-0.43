package com.mcslop.tensuralotm.mixin.client;

import com.mcslop.tensuralotm.client.LordOfMysteriesForm;
import com.mojang.blaze3d.vertex.PoseStack;
import de.jakob.lotm.rendering.bbmodel.BBModel;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Lord of Mysteries' mythical form wears the bridge's own tentacles, so the Fool's short ones are folded away for that one picture. */
@Mixin(value = BBModel.class, remap = false)
public abstract class LordFormMixin {
    @Shadow @Final private float[] scale;

    @Shadow
    public abstract int boneIndex(String name);

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;III)V", at = @At("HEAD"))
    private void tensuralotm$hideShortTentacles(PoseStack pose, MultiBufferSource buffers, int light, int overlay, int color, CallbackInfo ci) {
        if (!LordOfMysteriesForm.drawing) return;
        int bone = boneIndex("tentacles");
        if (bone >= 0) scale[bone * 3] = scale[bone * 3 + 1] = scale[bone * 3 + 2] = 0f;      // resetPose() undoes it
    }
}
