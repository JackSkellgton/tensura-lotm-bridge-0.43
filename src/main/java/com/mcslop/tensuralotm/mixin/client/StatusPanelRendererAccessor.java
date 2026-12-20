package com.mcslop.tensuralotm.mixin.client;

import de.jakob.lotm.rendering.StatusPanelRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** LOTM's own drawing of active toggles (Grafting etc.), the puppet timer and the sacrifice fuse, reused under the Beyonder bar. */
@Mixin(value = StatusPanelRenderer.class, remap = false)
public interface StatusPanelRendererAccessor {
    @Invoker("renderToggles")
    static void tensuralotm$renderToggles(GuiGraphics g, int startX, int y, int ringColor, float time, boolean dangerPremonition) {
        throw new AssertionError();
    }

    @Invoker("renderPuppetTimer")
    static void tensuralotm$renderPuppetTimer(GuiGraphics g, Minecraft mc, int x, int y, float time, float partial) {
        throw new AssertionError();
    }

    @Invoker("renderFuse")
    static void tensuralotm$renderFuse(GuiGraphics g, int x, int y, int width, float time) {
        throw new AssertionError();
    }

    @Accessor("GRIEFING_ICON")
    static ResourceLocation tensuralotm$griefingIcon() {
        throw new AssertionError();
    }
}
