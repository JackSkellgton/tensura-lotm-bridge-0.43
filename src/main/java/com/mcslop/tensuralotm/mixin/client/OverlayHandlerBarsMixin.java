package com.mcslop.tensuralotm.mixin.client;

import com.mcslop.tensuralotm.client.BeyonderBar;
import io.github.manasmods.tensura.handler.client.OverlayHandler;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the Beyonder bar as a third bar under Tensura's magicule and aura bars, inside Tensura's own layout. */
@Mixin(value = OverlayHandler.class, remap = false)
public abstract class OverlayHandlerBarsMixin {
    @Shadow
    private static GuiGraphics graphics;
    @Shadow
    private static Font font;
    @Shadow
    private static boolean isHardcore;

    @Inject(method = "renderStatusBars", at = @At("TAIL"))
    private static void tensuralotm$beyonderBar(CallbackInfo ci) {
        BeyonderBar.render(graphics, font, OverlayHandler.isLeftSide(1), isHardcore);
    }
}
