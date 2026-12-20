package com.mcslop.tensuralotm.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The game's own drawing of a bare arm in first person, for a hand whose item has grown into its arm (WornArtifacts). */
@Mixin(ItemInHandRenderer.class)
public interface ItemInHandRendererAccess {
    @Invoker("renderPlayerArm")
    void tensuralotm$renderPlayerArm(PoseStack pose, MultiBufferSource buffers, int light, float equipProgress, float swingProgress, HumanoidArm arm);
}
