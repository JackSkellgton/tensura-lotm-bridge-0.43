package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import de.jakob.lotm.network.PacketHandler;
import de.jakob.lotm.network.packets.toServer.OpenAbilityWheelPacket;
import de.jakob.lotm.network.packets.toServer.OpenIntrospectMenuPacket;
import de.jakob.lotm.network.packets.toServer.RequestCommandMenuPacket;
import de.jakob.lotm.network.packets.toServer.RequestOpenMarionetteMenuPacket;
import de.jakob.lotm.story.client.StoryJournalScreen;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.ClientBeyonderCache;
import de.jakob.lotm.util.data.AbilityWheelClientData;
import de.jakob.lotm.util.data.PathwayInfos;
import io.github.manasmods.tensura.client.screen.MainScreen;
import io.github.manasmods.tensura.client.screen.widgets.SimpleButton;
import io.github.manasmods.tensura.util.client.ScreenHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * LOTM's menus as real tabs of Tensura's Status Menu, in Tensura's own tab frames with their own icons.
 *  - Right column: the empty "coming soon" tabs become Pathway (LOTM's Pathway screen, with its Abilities, Quests,
 *    Acting, Corruption, Characteristics, Allies and Honorific Name panels), Ability Wheel, Marionettes and
 *    Subordinates.
 *  - Top row, either side of Tensura's Settings tab: Story Journal and LOTM Options.
 * Under the window: a Beyonder line with pathway, Sequence and spirituality.
 */
public final class MenuIntegration {
    private static final int GUI_W = 256;
    private static final int GUI_H = 163;

    private static final ResourceLocation RIGHT_TAB = ResourceLocation.fromNamespaceAndPath("tensura", "textures/gui/right_tab.png");
    private static final ResourceLocation TOP_TAB = ResourceLocation.fromNamespaceAndPath("tensura", "textures/gui/top_tab.png");
    /** Tensura's right tabs: 21x24 at x+233, from y+30 every 26 px; y+30 is the Status tab itself. */
    private static final int RIGHT_X = 233, RIGHT_FIRST_FREE_Y = 56, RIGHT_STEP = 26;
    /** Tensura's top tabs: 24x21 at y+2; its Settings tab sits at x+202. */
    private static final int TOP_Y = 2, SETTINGS_X = 202, GUIDE_X = 78;

    private enum Spot { RIGHT, TOP }

    private record Tab(String icon, String key, boolean enabled, Runnable action) {}

    public static void onInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof MainScreen screen)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        UUID id = mc.player.getUUID();
        boolean beyonder = ClientBeyonderCache.isBeyonder(id);
        int guiLeft = (screen.width - GUI_W) / 2;
        int guiTop = (screen.height - GUI_H) / 2;

        removeComingSoonTabs(event, guiLeft, guiTop);

        List<Tab> right = List.of(
                new Tab("pathway", "tensuralotm.menu.pathway", beyonder, () ->
                        PacketHandler.sendToServer(new OpenIntrospectMenuPacket(ClientBeyonderCache.getSequence(id), ClientBeyonderCache.getPathway(id)))),
                new Tab("wheel", "tensuralotm.menu.wheel", beyonder, () -> {
                    if (AbilityWheelClientData.hasAnyAbilities()) PacketHandler.sendToServer(new OpenAbilityWheelPacket());
                    else mc.player.displayClientMessage(Component.translatable("tensuralotm.menu.no_abilities"), true);
                }),
                new Tab("marionettes", "tensuralotm.menu.marionettes", beyonder, () ->
                        PacketHandler.sendToServer(new RequestOpenMarionetteMenuPacket())),
                new Tab("subordinates", "tensuralotm.menu.subordinates", true, () ->
                        PacketHandler.sendToServer(new RequestCommandMenuPacket(-1))));
        // First free slots of the right column (a newer Tensura may already use some of them).
        int y = guiTop + RIGHT_FIRST_FREE_Y;
        for (Tab tab : right) {
            while (slotTaken(event, guiLeft + RIGHT_X, y)) y += RIGHT_STEP;
            event.addListener(new LotmTab(Spot.RIGHT, guiLeft + RIGHT_X, y, tab));
            y += RIGHT_STEP;
        }

        // beside Tensura's own three on the left: right of them the menu's title stands
        event.addListener(new LotmTab(Spot.TOP, guiLeft + GUIDE_X, guiTop + TOP_Y,
                new Tab("guide", "tensuralotm.menu.guide", true, GuidebookScreen::open)));
        event.addListener(new LotmTab(Spot.TOP, guiLeft + SETTINGS_X - 26, guiTop + TOP_Y,
                new Tab("journal", "tensuralotm.menu.journal", true, () -> mc.setScreen(new StoryJournalScreen()))));
        event.addListener(new LotmTab(Spot.TOP, guiLeft + SETTINGS_X + 26, guiTop + TOP_Y,
                new Tab("options", "tensuralotm.menu.options", true, () -> openLotmConfig(mc, screen))));
    }

    /** Tensura's placeholder tabs on the right ("coming soon"): our tabs take their place. Real Tensura tabs stay. */
    private static void removeComingSoonTabs(ScreenEvent.Init.Post event, int guiLeft, int guiTop) {
        String comingSoon = ScreenHelper.getComingSoonComponent().getString();
        List<GuiEventListener> placeholders = new ArrayList<>();
        for (GuiEventListener listener : event.getListenersList()) {
            if (listener instanceof SimpleButton button && button.getX() == guiLeft + RIGHT_X
                    && comingSoon.equals(tooltipOf(button))) {
                placeholders.add(listener);
            }
        }
        placeholders.forEach(event::removeListener);
    }

    private static boolean slotTaken(ScreenEvent.Init.Post event, int x, int y) {
        for (GuiEventListener listener : event.getListenersList()) {
            if (listener instanceof AbstractWidget w && w.getX() == x && w.getY() == y) return true;
        }
        return false;
    }

    private static Field tooltipField;

    private static String tooltipOf(SimpleButton button) {
        try {
            if (tooltipField == null) {
                tooltipField = SimpleButton.class.getDeclaredField("tooltip");
                tooltipField.setAccessible(true);
            }
            Object tooltip = tooltipField.get(button);
            return tooltip instanceof Component c ? c.getString() : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Beyonder line under the window: pathway, Sequence name and spirituality. */
    public static void onRender(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof MainScreen screen)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        UUID id = mc.player.getUUID();
        Component line;
        if (!ClientBeyonderCache.isBeyonder(id)) {
            line = Component.translatable("tensuralotm.menu.not_beyonder");
        } else {
            String pathway = ClientBeyonderCache.getPathway(id);
            int seq = ClientBeyonderCache.getSequence(id);
            PathwayInfos infos = BeyonderData.pathwayInfos.get(pathway);
            String pathName = infos != null ? infos.getName() : pathway;
            String seqName = infos != null ? infos.getSequenceName(seq) : "";
            float max = BeyonderData.getMaxSpirituality(pathway, seq, mc.player);
            float cur = ClientBeyonderCache.getSpirituality(id);
            line = Component.translatable("tensuralotm.menu.beyonder_line", pathName, seq, seqName, Math.round(cur), Math.round(max));
        }
        int guiTop = (screen.height - GUI_H) / 2;
        event.getGuiGraphics().drawCenteredString(mc.font, line, screen.width / 2, guiTop + GUI_H + 3, 0xFFD9C6FF);
    }

    private static void openLotmConfig(Minecraft mc, Screen parent) {
        ModList.get().getModContainerById("lotmcraft")
                .flatMap(c -> c.getCustomExtension(IConfigScreenFactory.class).map(f -> f.createScreen(c, parent)))
                .ifPresent(mc::setScreen);
    }

    /** A tab in Tensura's frame (top: 24x21, right: 21x24; second half of the texture is the hover state) with a 16x16 icon. */
    private static final class LotmTab extends AbstractButton {
        private final Tab tab;
        private final Spot spot;
        private final ResourceLocation icon;

        LotmTab(Spot spot, int x, int y, Tab tab) {
            super(x, y, spot == Spot.TOP ? 24 : 21, spot == Spot.TOP ? 21 : 24, Component.translatable(tab.key()));
            this.tab = tab;
            this.spot = spot;
            this.icon = ResourceLocation.fromNamespaceAndPath(TensuraLotm.MODID, "textures/gui/tabs/" + tab.icon() + ".png");
            this.active = tab.enabled();
            setTooltip(Tooltip.create(tab.enabled() ? Component.translatable(tab.key())
                    : Component.translatable(tab.key()).append("\n").append(Component.translatable("tensuralotm.menu.not_beyonder"))));
        }

        @Override
        public void onPress() {
            tab.action().run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int w = getWidth(), h = getHeight();
            int v = active && isHoveredOrFocused() ? h : 0;
            g.blit(spot == Spot.TOP ? TOP_TAB : RIGHT_TAB, getX(), getY(), 0, v, w, h, w, h * 2);
            // Same icon offsets as Tensura's own tabs.
            int ix = spot == Spot.TOP ? getX() + 4 : getX() + 1;
            int iy = spot == Spot.TOP ? getY() + 3 : getY() + 4;
            g.blit(icon, ix, iy, 0, 0, 16, 16, 16, 16);
            if (!active) g.fill(ix, iy, ix + 16, iy + 16, 0x99202020);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }

    private MenuIntegration() {}
}
