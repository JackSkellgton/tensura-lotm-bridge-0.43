package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.artifact.ArrodesItem;
import com.mcslop.tensuralotm.artifact.ArtifactNet;
import com.mcslop.tensuralotm.artifact.DeathKnellItem;
import com.mcslop.tensuralotm.artifact.KnellMode;
import com.mcslop.tensuralotm.artifact.PoisonBottleItem;
import com.mcslop.tensuralotm.artifact.BloodVesselItem;
import com.mcslop.tensuralotm.artifact.SelenaAshesItem;
import com.mcslop.tensuralotm.artifact.SunBroochItem;
import com.mcslop.tensuralotm.artifact.SunEmblemItem;
import com.mojang.blaze3d.systems.RenderSystem;
import de.jakob.lotm.LOTMCraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The wheel of the bridge's artifacts, behind the key of LOTMCraft's own artifact wheel and dressed like it: everything the
 * artifact can do around the rim, the one it is set to lit up; a click or a number key chooses. Carrying several artifacts, the mouse wheel
 * turns from one to the next.
 */
public class ArtifactWheel extends Screen {
    private static final ResourceLocation RIM = ResourceLocation.fromNamespaceAndPath("lotmcraft", "textures/gui/abilities/ability_wheel_background.png");
    private static final int RIM_SIZE = 180, SLOT = 30;

    /** One thing on the rim. The icon is one of LOTMCraft's ability pictures. */
    protected record Entry(Component name, Component info, String icon, boolean lit, Runnable act) {}

    private final List<ArtifactKeys.Subject> subjects;
    private int at;
    private List<Entry> entries = List.of();
    private final long opened = System.currentTimeMillis();

    ArtifactWheel(List<ArtifactKeys.Subject> subjects) {
        super(Component.translatable("tensuralotm.wheel"));
        this.subjects = subjects;
    }

    // ---- what is on it -------------------------------------------------------------------------------------------------
    private static void send(String action, String arg) {
        PacketDistributor.sendToServer(new ArtifactNet.Act(action, arg));
    }

    private static Component text(String key) {
        return Component.translatable("tensuralotm.wheel." + key);
    }

    private static Entry simple(String key, String icon, boolean lit, Runnable act) {
        return new Entry(text(key), text(key + ".info"), icon, lit, act);
    }

    private ItemStack stack(LocalPlayer p) {
        return subjects.isEmpty() ? ItemStack.EMPTY : ArtifactKeys.stack(p, subjects.get(at));
    }

    protected List<Entry> list(LocalPlayer p) {
        List<Entry> out = new ArrayList<>();
        ItemStack stack = stack(p);
        if (stack.isEmpty()) return out;
        switch (subjects.get(at)) {
            case KNELL -> {
                String[] icons = {"air_bullet_ability", "weakness_investigation_ability", "execution_ability", "flesh_bullets_ability", "war_authority_ability"};
                for (KnellMode m : KnellMode.values()) {
                    out.add(new Entry(m.label(), m.info(), icons[m.ordinal()], DeathKnellItem.mode(stack) == m, () -> send("knell_mode", m.id())));
                }
                out.add(simple("knell_screen", "appraisal_ability", false, () -> minecraft.setScreen(new DeathKnellScreen())));
            }
            case ARRODES -> {
                boolean floats = ArtifactNet.FLOATING.containsKey(p.getId());
                boolean awake = floats || p.isHolding(s -> s.getItem() instanceof ArrodesItem);
                if (awake) out.add(simple("arrodes_ask", "divination_ability", false, () -> minecraft.setScreen(new ArrodesScreen())));
                out.add(simple(floats ? "arrodes_rest" : "arrodes_float", "mirror_projection_ability", floats, () -> send("arrodes_float", "")));
                if (awake) out.add(simple("arrodes_lightning", "lightning_ability", false, () -> send("arrodes_lightning", "")));
                boolean inside = de.jakob.lotm.beyonders.abilities.demoness.mirror.MirrorWorld.isMirrorWorld(p.level());
                if (awake) out.add(simple(inside ? "arrodes_mirror_out" : "arrodes_mirror", "mirror_world_traversal_ability", inside, () -> send("arrodes_mirror", "")));
            }
            case BROOCH -> {
                boolean held = p.getMainHandItem() == stack || p.getOffhandItem() == stack;
                for (SunBroochItem.Spell s : SunBroochItem.Spell.values()) {
                    out.add(new Entry(Component.translatable("lotmcraft." + s.ability), text(held ? "brooch_choose" : "brooch_cast"), s.ability,
                            held && SunBroochItem.spell(stack) == s, () -> send("brooch_spell", s.name())));
                }
            }
            case BOTTLE -> {
                boolean open = PoisonBottleItem.isOpen(stack);
                out.add(simple(open ? "bottle_close" : "bottle_open", "toxic_smoke_ability", open, () -> send("bottle_open", "")));
                out.add(simple("bottle_drug", "medical_treatment_ability", false, () -> send("bottle_drug", "")));
            }
            case EMBLEM -> {
                boolean lit = SunEmblemItem.isLit(stack);
                out.add(simple(lit ? "emblem_cover" : "emblem_light", "purification_halo_ability", lit, () -> send("emblem_light", "")));
            }
            case VESSEL -> {
                out.add(simple("vessel_steal", "ability_theft_ability", false, () -> send("vessel_steal", "")));
                BloodVesselItem.Loot loot = BloodVesselItem.loot(stack);
                if (loot == null || loot.ability().isEmpty()) break;
                String[] forms = BloodVesselItem.forms(loot, p);
                out.add(new Entry(BloodVesselItem.name(loot, p), text("vessel_cast"), loot.ability(), forms.length < 2, () -> send("vessel_cast", "")));
                for (int i = 0; forms.length > 1 && i < forms.length; i++) {
                    String form = String.valueOf(i);
                    out.add(new Entry(Component.translatable(forms[i]), text("vessel_form"), loot.ability(), loot.form() == i, () -> send("vessel_form", form)));
                }
            }
            case PUPPET -> out.add(simple("puppet_down", "marionette_controlling_ability", false, () -> send("puppet_down", "")));
            case MIRROR -> {
                out.add(simple("mirror_show", "mirror_eyes_ability", false, () -> send("mirror_show", "")));
                out.add(simple("mirror_self", "mirror_self_ability", false, () -> send("mirror_self", "")));
            }
            case ASHES -> {
                boolean open = SelenaAshesItem.isOpen(stack);
                out.add(simple(open ? "ashes_close" : "ashes_open", "night_domain_ability", open, () -> send("ashes_open", "")));
                out.add(simple("ashes_heart", "requiem_ability", false, () -> send("ashes_heart", "")));
            }
        }
        return out;
    }

    // ---- choosing ------------------------------------------------------------------------------------------------------
    private int radius() {
        return entries.size() <= 5 ? 85 : 95;
    }

    private double angle(int i) {
        return -Math.PI / 2 + i * 2 * Math.PI / entries.size();
    }

    /** The entry the mouse points at from the middle, or -1. */
    private int pointed(double mx, double my) {
        double dx = mx - width / 2.0, dy = my - height / 2.0;
        if (entries.isEmpty() || dx * dx + dy * dy < 30 * 30) return -1;
        return (int) Math.floorMod(Math.round((Math.atan2(dy, dx) + Math.PI / 2) / (2 * Math.PI) * entries.size()), (long) entries.size());
    }

    private void choose(int i) {
        if (i < 0 || i >= entries.size()) return;
        Entry e = entries.get(i);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f, 0.8f));
        onClose();
        e.act.run();
    }

    private void turn(int by) {
        if (subjects.size() < 2 || by == 0) return;
        at = Math.floorMod(at + by, subjects.size());
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.3f, 0.6f));
        tick();
    }

    @Override
    public void tick() {
        if (minecraft == null || minecraft.player == null) return;
        entries = list(minecraft.player);
        if (entries.isEmpty()) onClose();
    }

    @Override
    protected void init() {
        tick();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) choose(pointed(mx, my));
        else onClose();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        turn(sy > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (LOTMCraft.openArtifactWheel.matches(key, scan)) {
            onClose();
            return true;
        }
        if (key >= '1' && key <= '9') {
            choose(key - '1');
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** What the wheel is about, over it and in its middle. */
    protected Component heading() {
        return stack(minecraft.player).getHoverName();
    }

    protected void middle(GuiGraphics g, int cx, int cy) {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 50);
        g.pose().scale(2.6f, 2.6f, 1);
        g.renderItem(stack(minecraft.player), -8, -8);
        g.pose().popPose();
    }

    // ---- drawing -------------------------------------------------------------------------------------------------------
    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        renderTransparentBackground(g);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        if (minecraft == null || minecraft.player == null || entries.isEmpty()) return;
        int cx = width / 2, cy = height / 2;
        float grow = Mth.clamp((System.currentTimeMillis() - opened) / 160f, 0, 1);
        grow = 1 - (1 - grow) * (1 - grow) * (1 - grow);
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, grow);
        g.blit(RIM, cx - RIM_SIZE / 2, cy - RIM_SIZE / 2, 0, 0, RIM_SIZE, RIM_SIZE, RIM_SIZE, RIM_SIZE);
        g.setColor(1, 1, 1, 1);

        middle(g, cx, cy);

        int over = pointed(mx, my);
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            int x = cx + (int) Math.round(Math.cos(angle(i)) * radius() * grow), y = cy + (int) Math.round(Math.sin(angle(i)) * radius() * grow);
            int half = (i == over ? SLOT + 4 : SLOT) / 2;
            int edge = e.lit ? 0xFFFFD98A : i == over ? 0xFFC4A8E3 : 0xFF9989AB;
            g.fill(x - half - 1, y - half - 1, x + half + 1, y + half + 1, edge);
            g.fill(x - half, y - half, x + half, y + half, e.lit ? 0xFF3B2C18 : 0xFF17121F);
            int size = half * 2 - 4;
            g.blit(ResourceLocation.fromNamespaceAndPath("lotmcraft", "textures/abilities/" + e.icon + ".png"), x - size / 2, y - size / 2, size, size, 0, 0, 1, 1, 1, 1);
        }
        g.drawCenteredString(font, heading(), cx, cy - radius() - 42, 0xFFE9DDF7);
        if (over >= 0) {
            Entry e = entries.get(over);
            int y = cy + radius() + 26;
            g.drawCenteredString(font, e.name, cx, y, e.lit ? 0xFFFFD98A : 0xFFC4A8E3);
            for (var line : font.split(e.info, 260)) g.drawString(font, line, cx - font.width(line) / 2, y += 11, 0xFFB5ABC2);
        } else if (subjects.size() > 1) {
            g.drawCenteredString(font, text("turn"), cx, cy + radius() + 26, 0xFF8E84A0);
        }
    }
}
