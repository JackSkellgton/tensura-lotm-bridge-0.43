package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.mixin.client.StatusPanelRendererAccessor;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.beyonders.abilities.fool.marionettes.ClientPuppetTimerCache;
import de.jakob.lotm.rendering.HudTheme;
import de.jakob.lotm.rendering.HudWidgets;
import de.jakob.lotm.rendering.StatusPanelRenderer;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.ClientBeyonderCache;
import de.jakob.lotm.util.data.ClientLuckPerceptionCache;
import io.github.manasmods.tensura.util.client.RenderHelper;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.UUID;

/**
 * The Beyonder bar: a third bar under Tensura's magicule and aura bars, drawn with Tensura's own bar frame so it
 * looks like them, filled purple with spirituality. Next to it: Sequence and sanity. Under it: LOTM's active
 * toggles (Grafting and other buffs), puppet timer, luck and sacrifice fuse. Replaces LOTM's separate status panel.
 * Everything is drawn inside Tensura's bars layout, so it moves and scales with Tensura's HUD settings.
 */
public final class BeyonderBar {
    private static final ResourceLocation SURVIVAL_BARS = ResourceLocation.fromNamespaceAndPath("tensura", "textures/player_hud/main_hud_bars.png");
    private static final ResourceLocation CREATIVE_BARS = ResourceLocation.fromNamespaceAndPath("tensura", "textures/player_hud/creative_hud_bars.png");
    private static final ResourceLocation HARDCORE_BARS = ResourceLocation.fromNamespaceAndPath("tensura", "textures/player_hud/hardcore_hud_bars.png");
    /** Tensura's bars frame is 81x23: two 67x9 bars at y 2 and y 12. Its lower half (rows 11-22) frames a third one. */
    private static final int FRAME_W = 81, FRAME_H = 23, HALF_V = 11, HALF_H = 12;
    private static final int BAR_W = 67, BAR_H = 9, BAR_Y = 22, FRAME_Y = 21;
    /** Purple fill, one colour per pixel row, light on top like Tensura's bars. */
    private static final int[] FILL = {0xFFE6CCFF, 0xFFCBA0FF, 0xFFB07CF7, 0xFFA26BEF, 0xFF9459E4, 0xFF8649D6, 0xFF773CC4, 0xFF6631AE, 0xFF542693};
    private static final int SOCKET_STEP = 24;

    private static long lastDrawn;

    /** True if the Beyonder bar was drawn in the last few frames, so LOTM's own panel should stay hidden. */
    public static boolean isShowing() {
        return System.currentTimeMillis() - lastDrawn < 250;
    }

    public static void render(GuiGraphics g, Font font, boolean left, boolean hardcore) {
        Minecraft mc = Minecraft.getInstance();
        if (g == null || font == null || mc.player == null || !HudIntegration.REPLACE_LOTM_PANEL.get()) return;
        UUID id = mc.player.getUUID();
        if (!ClientBeyonderCache.isBeyonder(id)) return;
        lastDrawn = System.currentTimeMillis();

        String pathway = ClientBeyonderCache.getPathway(id);
        int sequence = ClientBeyonderCache.getSequence(id);
        int color = HudTheme.pathwayColor(pathway);
        float max = BeyonderData.getMaxSpirituality(pathway, sequence, mc.player);
        float cur = ClientBeyonderCache.getSpirituality(id);
        float fraction = max > 0 ? Mth.clamp(cur / max, 0f, 1f) : 0f;

        // Frame: the lower half of Tensura's own bars frame, one bar further down (mirrored like Tensura's when on the right).
        ResourceLocation frame = mc.player.isCreative() ? CREATIVE_BARS : hardcore ? HARDCORE_BARS : SURVIVAL_BARS;
        RenderHelper.preciseBlit(g, frame, 0f, FRAME_Y, FRAME_W, HALF_H, 1f, 0f, HALF_V,
                left ? FRAME_W : -FRAME_W, HALF_H, FRAME_W, FRAME_H, true);

        // Fill
        int width = Mth.clamp((int) (BAR_W * fraction), 0, BAR_W);
        int x = left ? 5 : 76 - width;
        for (int row = 0; row < BAR_H; row++) {
            g.fill(x, BAR_Y + row, x + width, BAR_Y + row + 1, FILL[row]);
        }
        RenderHelper.drawCenteredText(g, font, (int) (fraction * 100f) + "%", left ? 5 : 9, BAR_Y + 1, BAR_W, 0xFFFFFF);

        // Sequence and sanity, right beside the bar
        float sanity = Mth.clamp(mc.player.getData(ModAttachments.SANITY_COMPONENT.get()).getSanity(), 0f, 1f);
        int sanityPct = Math.round(sanity * 100f);
        int sanityColor = sanity > 0.7f ? 0x7CE08A : sanity > 0.35f ? 0xF2D15C : 0xF0605A;
        String seqText = "Seq " + sequence;
        String sanText = sanityPct + "%";
        int infoW = font.width(seqText) + 4 + font.width(sanText);
        int infoX = left ? FRAME_W + 2 : -2 - infoW;
        g.drawString(font, seqText, infoX, BAR_Y + 1, color | 0xFF000000, true);
        g.drawString(font, sanText, infoX + font.width(seqText) + 4, BAR_Y + 1, sanityColor | 0xFF000000, true);
        if (BeyonderData.isGriefingEnabled(mc.player)) {
            int gx = left ? infoX + infoW + 3 : infoX - 12;
            HudWidgets.drawIcon(g, StatusPanelRendererAccessor.tensuralotm$griefingIcon(), gx, BAR_Y, 9);
        }

        // Below the bar: sacrifice fuse, puppet timer, luck, then active toggles (Grafting and other buffs)
        DeltaTracker dt = mc.getTimer();
        float time = HudTheme.time(mc, dt);
        StatusPanelRendererAccessor.tensuralotm$renderFuse(g, 9, FRAME_Y + HALF_H + 1, BAR_W - 8, time);
        int rowY = FRAME_Y + HALF_H + 4;
        if (ClientPuppetTimerCache.isActive()) {
            StatusPanelRendererAccessor.tensuralotm$renderPuppetTimer(g, mc, 2, rowY, time, dt.getGameTimeDeltaPartialTick(false));
            rowY += 13;
        }
        if (ClientLuckPerceptionCache.isActive()) {
            HudWidgets.drawLuckChip(g, font, 2, rowY, ClientLuckPerceptionCache.getSelfLuck(), time, 1f);
            rowY += HudWidgets.LUCK_CHIP_H + 3;
        }
        boolean danger = StatusPanelRenderer.activeDangerPremonition.contains(id);
        int toggles = StatusPanelRenderer.activeToggleAbilities.size() + (danger ? 1 : 0);
        int startX = left ? 0 : FRAME_W - toggles * SOCKET_STEP;
        StatusPanelRendererAccessor.tensuralotm$renderToggles(g, startX, rowY, color, time, danger);
    }

    private BeyonderBar() {}
}
