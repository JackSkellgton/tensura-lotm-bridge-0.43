package com.mcslop.tensuralotm.mixin.client;

import com.mcslop.tensuralotm.client.CutsceneView;
import de.jakob.lotm.rendering.ShaderManager;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** LOTMCraft takes down every screen effect that is not its own, each frame; while somebody loses control the colours stay drained. */
@Mixin(value = ShaderManager.class, remap = false)
public abstract class ShaderManagerMixin {
    @Inject(method = "onRenderLevelStage", at = @At("HEAD"), cancellable = true, require = 0)
    private static void tensuralotm$cutscene(RenderLevelStageEvent event, CallbackInfo ci) {
        if (CutsceneView.drains() || com.mcslop.tensuralotm.client.PathLooksRender.takes()) ci.cancel();
    }
}
