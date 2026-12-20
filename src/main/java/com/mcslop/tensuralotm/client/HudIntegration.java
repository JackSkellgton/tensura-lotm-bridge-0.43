package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.BridgeConfig;
import io.github.manasmods.tensura.handler.client.OverlayHandler;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.lang.reflect.Field;

/**
 * Fits LOTM's HUD around Tensura's instead of on top of it:
 *  - LOTM's status panel (Sequence medallion, spirituality, sanity, puppet timer, luck, active toggles) is drawn
 *    directly under Tensura's HP and magicule/aura bars rather than over the HP bar;
 *  - LOTM's own ability bar, selected-ability icon, shared and artifact abilities work as in LOTM.
 * With the shared resource pool on, LOTM's spirituality tube and Tensura's magicule bar show the same pool.
 */
public final class HudIntegration {
    private static final ResourceLocation LOTM_STATUS_PANEL = ResourceLocation.fromNamespaceAndPath("lotmcraft", "status_panel");
    /** LOTM's panel starts this far from the top-left corner. */
    private static final int LOTM_PANEL_ORIGIN_Y = 6;
    private static final int FALLBACK_TENSURA_BOTTOM = 69;

    // ---- client config: config/tensuralotm-client.toml ----
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue REPLACE_LOTM_PANEL = B
            .comment("Replace LOTM's status panel (spirituality tube, medallion, sanity dial) with a purple Beyonder bar under",
                    "Tensura's magicule and aura bars, with Sequence, sanity and active toggles next to and under it.")
            .define("replaceLotmPanelWithBeyonderBar", true);
    public static final ModConfigSpec.BooleanValue PANEL_BELOW_TENSURA = B
            .comment("Draw LOTM's status panel under Tensura's HP and magicule bars instead of over them.")
            .define("lotmPanelBelowTensuraHud", true);
    public static final ModConfigSpec.IntValue PANEL_EXTRA_X = B.comment("Extra horizontal shift for LOTM's status panel.")
            .defineInRange("lotmPanelOffsetX", 0, -4000, 4000);
    public static final ModConfigSpec.IntValue PANEL_EXTRA_Y = B.comment("Extra vertical shift for LOTM's status panel.")
            .defineInRange("lotmPanelOffsetY", 0, -4000, 4000);
    public static final ModConfigSpec SPEC = B.build();

    private static boolean pushed;
    private static Field statusScaleField;
    private static Field barsScaleField;
    private static boolean reflectionFailed;

    public static void registerListeners(IEventBus gameBus) {
        gameBus.addListener(EventPriority.LOWEST, HudIntegration::onLayerPre);
        gameBus.addListener(EventPriority.LOWEST, HudIntegration::onLayerPost);
    }

    private static void onLayerPre(RenderGuiLayerEvent.Pre event) {
        ResourceLocation name = event.getName();
        if (name.equals(LOTM_STATUS_PANEL) && REPLACE_LOTM_PANEL.get() && BeyonderBar.isShowing()) {
            event.setCanceled(true); // the Beyonder bar under Tensura's bars shows all of it
            return;
        }
        if (name.equals(LOTM_STATUS_PANEL) && PANEL_BELOW_TENSURA.get()) {
            int dy = Math.max(0, tensuraHudBottom() + 3 - LOTM_PANEL_ORIGIN_Y);
            event.getGuiGraphics().pose().pushPose();
            event.getGuiGraphics().pose().translate(PANEL_EXTRA_X.get(), dy + PANEL_EXTRA_Y.get(), 0);
            pushed = true;
        }
    }

    private static void onLayerPost(RenderGuiLayerEvent.Post event) {
        if (pushed && event.getName().equals(LOTM_STATUS_PANEL)) {
            event.getGuiGraphics().pose().popPose();
            pushed = false;
        }
    }

    /** Lowest screen Y used by Tensura's status block (HP/spiritual HP) and its magicule/aura bars, if top-left. */
    static int tensuraHudBottom() {
        try {
            if (!OverlayHandler.isLeftSide(0)) return 0; // Tensura's status block is on the right: no overlap
            float[] status = OverlayHandler.getPositionsById(0);
            float[] bars = OverlayHandler.getPositionsById(1);
            float statusScale = scale(true);
            float barsScale = scale(false);
            if (status == null || bars == null || statusScale <= 0 || barsScale <= 0) return FALLBACK_TENSURA_BOTTOM;
            float statusBottom = status[1] + 44f * statusScale;
            float barsTop = OverlayHandler.isDefaultRendering(1) ? barsScale * bars[1] + status[1] : bars[1];
            float barsBottom = barsTop + 23f * barsScale;
            int bottom = (int) Math.ceil(Math.max(statusBottom, barsBottom));
            return bottom > 0 ? bottom : FALLBACK_TENSURA_BOTTOM;
        } catch (Throwable t) {
            return FALLBACK_TENSURA_BOTTOM;
        }
    }

    /** Tensura keeps its HUD scales private; read them, or assume 1x if that ever fails. */
    private static float scale(boolean status) {
        if (reflectionFailed) return 1f;
        try {
            if (statusScaleField == null) {
                statusScaleField = OverlayHandler.class.getDeclaredField("statusScale");
                statusScaleField.setAccessible(true);
                barsScaleField = OverlayHandler.class.getDeclaredField("barsScale");
                barsScaleField.setAccessible(true);
            }
            return (status ? statusScaleField : barsScaleField).getFloat(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            reflectionFailed = true;
            return 1f;
        }
    }

    private HudIntegration() {}
}
