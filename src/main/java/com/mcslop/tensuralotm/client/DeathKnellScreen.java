package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.artifact.ArtifactNet;
import com.mcslop.tensuralotm.artifact.DeathKnellItem;
import com.mcslop.tensuralotm.artifact.KnellMode;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Introspecting Death Knell: its five ways to fire and what each costs, the cylinder, and the price it has taken. With
 * Iron's Arms 'n Artifice, a button opens that mod's modifier screen for it.
 */
public class DeathKnellScreen extends Screen {
    private static final int W = 316, H = 206, ROW = 23;
    private static final boolean IRONS = ModList.get().isLoaded("irons_artifice");
    private int left, top;
    private int asked;

    public DeathKnellScreen() {
        super(Component.translatable("item.tensuralotm.death_knell"));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        PacketDistributor.sendToServer(new ArtifactNet.Act("knell_status", ""));
        int y = top + H - 26;
        if (IRONS) {
            addRenderableWidget(Button.builder(Component.translatable("tensuralotm.death_knell.screen.modifiers"), b -> {
                onClose();
                DeathKnellRender.openModifiers();
            }).bounds(left + 10, y, 94, 18).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(left + W - 70, y, 60, 18).build());
    }

    private ItemStack gun() {
        return minecraft != null && minecraft.player != null ? minecraft.player.getMainHandItem() : ItemStack.EMPTY;
    }

    @Override
    public void tick() {
        if (!DeathKnellItem.isGun(gun())) {
            onClose();
            return;
        }
        if (++asked % 40 == 0) PacketDistributor.sendToServer(new ArtifactNet.Act("knell_status", ""));
    }

    private int rowX() {
        return left + 112;
    }

    private int rowY(int i) {
        return top + 34 + i * ROW;
    }

    private KnellMode at(double mx, double my) {
        for (KnellMode m : KnellMode.values()) {
            int y = rowY(m.ordinal());
            if (mx >= rowX() && mx < left + W - 10 && my >= y && my < y + ROW - 3) return m;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        KnellMode m = at(mx, my);
        if (m != null && button == 0) {
            PacketDistributor.sendToServer(new ArtifactNet.Act("knell_mode", m.id()));
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.8f));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    /** The mod's own keys close and cycle here as well. */
    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        var keys = ArtifactKeys.keys();
        if (keys != null) {
            if (keys[0] != null && keys[0].matches(key, scan)) {
                onClose();
                return true;
            }
            for (int i = 1; i < 3; i++) {
                if (keys[i] != null && keys[i].matches(key, scan)) {
                    PacketDistributor.sendToServer(new ArtifactNet.Act("knell_cycle", i == 1 ? "-1" : "1"));
                    return true;
                }
            }
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        renderTransparentBackground(g);
        g.fill(left - 2, top - 2, left + W + 2, top + H + 2, 0xFF5E1219);
        g.fill(left - 1, top - 1, left + W + 1, top + H + 1, 0xFF120608);
        g.fillGradient(left, top, left + W, top + H, 0xFA1B0B0E, 0xFA0B0708);
        g.fillGradient(left + 1, top + 1, left + W - 1, top + 26, 0xFF3A0D13, 0x003A0D13);
        g.fill(left + 106, top + 32, left + 107, top + H - 34, 0x605E1219);
        g.fill(left + 10, top + H - 33, left + W - 10, top + H - 32, 0x605E1219);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        ItemStack gun = gun();
        if (!DeathKnellItem.isGun(gun) || minecraft == null || minecraft.player == null) return;
        KnellMode mode = DeathKnellItem.mode(gun);
        g.drawString(font, title, left + 10, top + 8, 0xFFE8B4B4);
        Component grade = Component.translatable("tensuralotm.death_knell.grade.short");
        g.drawString(font, grade, left + W - 10 - font.width(grade), top + 8, 0xFF9A6468);

        // the gun, and its cylinder seen from behind
        g.pose().pushPose();
        g.pose().translate(left + 56, top + 66, 40);
        g.pose().scale(4.4f, 4.4f, 1f);
        g.renderItem(gun, -8, -8);
        g.pose().popPose();
        int rounds = IRONS ? DeathKnellRender.rounds(gun) : DeathKnellItem.rounds(gun);
        int cx = left + 56, cy = top + 132;
        disc(g, cx, cy, 22, 0xFF2A2A30);
        disc(g, cx, cy, 21, 0xFF4A4C56);
        disc(g, cx, cy, 4, 0xFF1A1A1E);
        for (int i = 0; i < 6; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 3;
            int x = cx + (int) Math.round(13 * Math.cos(a)), y = cy + (int) Math.round(13 * Math.sin(a));
            disc(g, x, y, 5, 0xFF121216);
            if (i < rounds) {
                disc(g, x, y, 4, 0xFFC79A45);
                disc(g, x, y, 1, 0xFFEFEFF4);
            }
        }
        Component count = Component.translatable("tensuralotm.death_knell.screen.rounds", rounds, 6);
        g.drawString(font, count, cx - font.width(count) / 2, top + 157, 0xFFB9A9A4, false);

        // the modes
        boolean beyonder = BeyonderData.isBeyonder(minecraft.player);
        KnellMode hovered = at(mx, my);
        for (KnellMode m : KnellMode.values()) {
            int x = rowX(), y = rowY(m.ordinal()), r = left + W - 10;
            boolean on = m == mode;
            g.fill(x, y, r, y + ROW - 3, on ? 0xFF6A1620 : m == hovered ? 0xFF33161A : 0xFF1E1113);
            if (on) g.fill(x, y, x + 2, y + ROW - 3, 0xFFFF5A5A);
            boolean can = m == KnellMode.NORMAL || DeathKnellItem.canPour(minecraft.player, m);
            g.drawString(font, m.label(), x + 8, y + 6, on ? 0xFFFFE6E0 : can ? 0xFFD6BDB8 : 0xFF7A6664);
            String cost = m.cost == 0 ? "-" : Math.round(m.cost * 100) + "%";
            g.drawString(font, cost, r - 7 - font.width(cost), y + 6, can ? 0xFFB48CFF : 0xFF6E5A80, false);
        }
        KnellMode told = hovered != null ? hovered : mode;
        int y = rowY(5) + 1;
        for (var line : font.split(told.info(), left + W - 12 - rowX())) {
            g.drawString(font, line, rowX(), y, 0xFFA08C88, false);
            y += 9;
            if (y > top + H - 40) break;
        }

        // the price
        Component price;
        long left2 = (ArtifactNet.phobiaUntil - System.currentTimeMillis()) / 1000;
        if (!ArtifactNet.phobia.isEmpty() && left2 > 0) {
            price = Component.translatable("tensuralotm.death_knell.screen.phobia", Component.translatable("tensuralotm.phobia." + ArtifactNet.phobia),
                    String.format("%d:%02d", left2 / 60, left2 % 60));
        } else {
            price = Component.translatable(beyonder ? "tensuralotm.death_knell.screen.no_phobia" : "tensuralotm.death_knell.screen.no_beyonder");
        }
        int px = left + (IRONS ? 110 : 10), room = left + W - 76 - px;
        int py = top + H - 28;
        for (var line : font.split(price, room)) {
            g.drawString(font, line, px, py, 0xFFC79ADB, false);
            py += 9;
            if (py > top + H - 10) break;
        }
        Component keys = Component.translatable("tensuralotm.death_knell.screen.keys", ArtifactKeys.label(1), ArtifactKeys.label(2));
        g.drawString(font, keys, left + (W - font.width(keys)) / 2, top + H + 6, 0xFF8C7A78);
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int colour) {
        for (int y = -r; y <= r; y++) {
            int half = (int) Math.round(Mth.sqrt((r + 0.4f) * (r + 0.4f) - y * y));
            g.fill(cx - half, cy + y, cx + half + 1, cy + y + 1, colour);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
