package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.CastleDivination;
import com.mcslop.tensuralotm.link.CastleDivination.Choice;
import com.mcslop.tensuralotm.link.CastleDivination.Subject;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Divination above the gray fog: what to ask about (left), in which world and what exactly (middle), and what was seen
 * (right), where a pendulum swings while the fog is searched. A double click, Enter or the button divines.
 */
public class CastleDivinationScreen extends Screen {
    private static final ResourceLocation FOG = TensuraLotm.id("textures/misc/gray_fog.png");
    private static final int H = 224, SIDE = 64, ROW = 12;
    private static final int PALE = 0xFFE4E9F5, DIM = 0xFF8C95A8, CRIMSON = 0xFFD0605C;

    /** Kept until the next opening, so the screen can be closed and the subject stays. */
    private Subject subject = Subject.PLACES;
    private List<String> worlds = List.of();
    private String world = "minecraft:overworld", picked = "";
    private int left, top, wide, mid, scroll, textScroll;
    private long lastClick;
    private EditBox search;
    private Button divine, look, threads;
    private boolean asked;

    public CastleDivinationScreen() {
        super(Component.translatable("tensuralotm.divination.title"));
        CastleDivination.Open open = CastleDivination.clientOpen;
        if (open == null) return;
        worlds = open.worlds();
        world = open.world();
        Subject first = Subject.of(open.subject());
        if (first != null) subject = first;
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("tensuralotm.divination." + key, args);
    }

    @Override
    protected void init() {
        wide = Math.min(width - 12, 400);
        left = (width - wide) / 2;
        top = (height - H) / 2;
        mid = (wide - SIDE) / 2;
        String typed = search == null ? "" : search.getValue();
        search = new EditBox(font, listX(), top + 40, mid - 10, 13, t("search"));
        search.setHint(t("search").copy().withColor(0x66708A));
        search.setMaxLength(60);
        search.setValue(typed);
        search.setResponder(s -> scroll = 0);
        addRenderableWidget(search);
        divine = addRenderableWidget(Button.builder(t("divine"), b -> divine()).bounds(listX(), top + H - 24, mid - 10, 18).build());
        int half = (left + wide - 10 - seenX() - 6) / 2;
        look = addRenderableWidget(Button.builder(t("look"), b -> reach("look")).bounds(seenX() + 2, top + H - 26, half, 18).build());
        threads = addRenderableWidget(Button.builder(t("threads"), b -> reach("threads")).bounds(seenX() + 6 + half, top + H - 26, half, 18).build());
        look.visible = threads.visible = false;
        if (!asked) ask();
        asked = true;
    }

    /** Through the Door of Light: to look at whoever was just divined, or to take their threads. */
    private void reach(String how) {
        PacketDistributor.sendToServer(new CastleDivination.Ask(how, "", "", ""));
        onClose();
    }

    private void ask() {
        picked = "";
        scroll = textScroll = 0;
        CastleDivination.clientOptions = null;
        CastleDivination.clientAnswer = null;
        PacketDistributor.sendToServer(new CastleDivination.Ask("list", subject.id(), world, ""));
    }

    private boolean busy() {
        CastleDivination.Answer answer = CastleDivination.clientAnswer;
        return answer != null && !answer.done();
    }

    private void divine() {
        if (picked.isEmpty() || busy()) return;
        textScroll = 0;
        CastleDivination.clientAnswer = new CastleDivination.Answer(false, 0, false, false, List.of());
        PacketDistributor.sendToServer(new CastleDivination.Ask("cast", subject.id(), world, picked));
    }

    /** What can be asked, narrowed by the search box; null while the server has not answered yet. */
    private List<Choice> choices() {
        CastleDivination.Options options = CastleDivination.clientOptions;
        if (options == null || !options.subject().equals(subject.id()) || !options.world().equals(world)) return null;
        String word = search.getValue().trim().toLowerCase(Locale.ROOT);
        if (word.isEmpty()) return options.choices();
        List<Choice> out = new ArrayList<>();
        for (Choice c : options.choices()) {
            if ((c.label().getString() + " " + c.note().getString()).toLowerCase(Locale.ROOT).contains(word)) out.add(c);
        }
        return out;
    }

    // ---- where things are -----------------------------------------------------------------------------------------------
    private int listX() {
        return left + SIDE + 8;
    }

    private int listY() {
        return top + 57;
    }

    private int rows() {
        return (top + H - 28 - listY()) / ROW;
    }

    private int seenX() {
        return left + SIDE + mid + 6;
    }

    private int subjectAt(double mx, double my) {
        if (mx < left + 4 || mx >= left + SIDE) return -1;
        int i = Mth.floor((my - top - 24) / 20);
        return i >= 0 && i < Subject.values().length ? i : -1;
    }

    private boolean onWorld(double mx, double my) {
        return subject.worldly && mx >= listX() && mx < listX() + mid - 10 && my >= top + 23 && my < top + 37;
    }

    private void click() {
        if (minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
    }

    private void turnWorld(int by) {
        if (worlds.size() < 2 || busy()) return;
        world = worlds.get(Math.floorMod(worlds.indexOf(world) + by, worlds.size()));
        click();
        ask();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int s = subjectAt(mx, my);
        if (s >= 0 && !busy()) {
            subject = Subject.values()[s];
            search.setValue("");
            click();
            ask();
            return true;
        }
        if (onWorld(mx, my)) {
            turnWorld(button == 1 || mx < listX() + 12 ? -1 : 1);
            return true;
        }
        List<Choice> choices = choices();
        int row = Mth.floor((my - listY()) / ROW);
        if (choices != null && mx >= listX() && mx < listX() + mid - 10 && row >= 0 && row < rows() && row + scroll < choices.size()) {
            String key = choices.get(row + scroll).key();
            boolean twice = key.equals(picked) && Util.getMillis() - lastClick < 350;
            picked = key;
            lastClick = Util.getMillis();
            click();
            if (twice) divine();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            List<Choice> choices = choices();
            if (picked.isEmpty() && choices != null && !choices.isEmpty()) picked = choices.getFirst().key();
            divine();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int by = dy > 0 ? -1 : 1;
        if (onWorld(mx, my)) {
            turnWorld(by);
        } else if (mx >= seenX() - 4) {
            textScroll = Math.max(0, textScroll + by * 2);
        } else {
            List<Choice> choices = choices();
            scroll = Mth.clamp(scroll + by * 3, 0, choices == null ? 0 : Math.max(0, choices.size() - rows()));
        }
        return true;
    }

    // ---- drawing ---------------------------------------------------------------------------------------------------------
    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        renderTransparentBackground(g);
        g.fill(left - 2, top - 2, left + wide + 2, top + H + 2, 0xFF9AA3B5);
        g.fill(left - 1, top - 1, left + wide + 1, top + H + 1, 0xFF0B0D12);
        g.fillGradient(left, top, left + wide, top + H, 0xFA1B1F29, 0xFA0B0D12);
        // the fog drifts behind the words
        float t = (Util.getMillis() % 512_000L) / 1000f;
        g.enableScissor(left, top, left + wide, top + H);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor(1f, 1f, 1f, 0.13f);
        g.blit(FOG, left, top, 0, t * 5f, t * 2f, wide, H, 256, 256);
        g.setColor(1f, 1f, 1f, 0.09f);
        g.blit(FOG, left, top, 0, -t * 3f, t * 4f, wide, H, 256, 256);
        g.setColor(1f, 1f, 1f, 1f);
        g.disableScissor();
        g.fillGradient(left + 1, top + 1, left + wide - 1, top + 18, 0xC03A4152, 0x003A4152);
        g.fill(left + SIDE + 2, top + 22, left + SIDE + 3, top + H - 6, 0x509AA3B5);
        g.fill(seenX() - 3, top + 22, left + wide - 6, top + H - 6, 0x70060810);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        boolean busy = busy();
        CastleDivination.Answer said = CastleDivination.clientAnswer;
        look.visible = threads.visible = said != null && said.done() && said.reach();
        divine.active = !picked.isEmpty() && !busy;
        divine.setMessage(t(busy ? "divining" : "divine"));
        super.render(g, mx, my, partial);
        g.drawString(font, title, left + 8, top + 7, PALE);

        int hoverSubject = subjectAt(mx, my);
        for (int i = 0; i < Subject.values().length; i++) {
            Subject s = Subject.values()[i];
            int y = top + 24 + i * 20;
            g.fill(left + 5, y, left + SIDE, y + 18, s == subject ? 0xC04A5268 : i == hoverSubject ? 0x90343B4C : 0x501E2330);
            if (s == subject) g.fill(left + 5, y, left + 7, y + 18, CRIMSON);
            g.drawString(font, t("subject." + s.id()), left + 11, y + 5, s == subject ? 0xFFFFFFFF : DIM, false);
        }

        int w = mid - 10;
        if (subject.worldly) {
            boolean hover = onWorld(mx, my);
            g.fill(listX(), top + 23, listX() + w, top + 37, hover ? 0xC03A4152 : 0x80232836);
            String name = trim(CastleDivination.pretty(ResourceLocation.parse(world)), w - 28);
            g.drawString(font, "<", listX() + 4, top + 26, DIM, false);
            g.drawString(font, ">", listX() + w - 9, top + 26, DIM, false);
            g.drawString(font, name, listX() + (w - font.width(name)) / 2, top + 26, PALE, false);
        } else {
            g.drawString(font, t("subject." + subject.id()), listX(), top + 26, PALE, false);
        }

        Component tip = null;
        List<Choice> choices = choices();
        if (choices == null || choices.isEmpty()) {
            g.drawWordWrap(font, t(choices == null ? "loading" : "empty"), listX() + 2, listY() + 3, w - 4, DIM);
        } else {
            int rows = rows();
            scroll = Mth.clamp(scroll, 0, Math.max(0, choices.size() - rows));
            for (int i = 0; i < rows && i + scroll < choices.size(); i++) {
                Choice c = choices.get(i + scroll);
                int y = listY() + i * ROW;
                boolean on = c.key().equals(picked), hover = my >= y && my < y + ROW && mx >= listX() && mx < listX() + w;
                if (on || hover) g.fill(listX(), y, listX() + w, y + ROW, on ? 0xC04A5268 : 0x60343B4C);
                int x = listX() + 2;
                ItemStack icon = icon(c.key());
                if (!icon.isEmpty()) {
                    g.pose().pushPose();
                    g.pose().translate(x, y + 1, 0);
                    g.pose().scale(0.625f, 0.625f, 1f);
                    g.renderItem(icon, 0, 0);
                    g.pose().popPose();
                    x += 12;
                }
                int room = listX() + w - 5 - x, note = font.width(c.note());
                String label = c.label().getString();
                boolean fits = font.width(label) + note + 6 <= room;
                g.drawString(font, trim(label, fits ? room - note - 4 : room), x, y + 2, on ? 0xFFFFFFFF : PALE, false);
                if (fits && note > 0) g.drawString(font, c.note(), listX() + w - 5 - note, y + 2, DIM, false);
                else if (hover) tip = note > 0 ? c.label().copy().append("\n").append(c.note()) : font.width(label) > room ? c.label() : null;
            }
            if (choices.size() > rows) {
                int track = rows * ROW, bar = Math.max(8, track * rows / choices.size()), at = (track - bar) * scroll / (choices.size() - rows);
                g.fill(listX() + w - 2, listY() + at, listX() + w, listY() + at + bar, 0xA09AA3B5);
            }
        }
        seen(g, busy);
        if (tip != null) g.renderTooltip(font, font.split(tip, 200), mx, my);
    }

    /** The right side: the pendulum while the fog is searched, else what it showed. */
    private void seen(GuiGraphics g, boolean busy) {
        int x = seenX() + 2, w = left + wide - 10 - x, y = top + 27, bottom = top + H - (look.visible ? 30 : 10);
        CastleDivination.Answer answer = CastleDivination.clientAnswer;
        if (busy) {
            pendulum(g, x + w / 2f, top + 52, 62);
            float progress = answer == null ? 0 : answer.progress();
            Component name = t("divining");
            g.drawString(font, name, x + (w - font.width(name)) / 2, top + 146, DIM, false);
            if (progress > 0) {
                g.fill(x + 8, top + 160, x + w - 8, top + 162, 0x60343B4C);
                g.fill(x + 8, top + 160, x + 8 + (int) ((w - 16) * Mth.clamp(progress, 0, 1)), top + 162, CRIMSON);
            }
            return;
        }
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (answer == null) {
            lines.addAll(font.split(t("about." + subject.id()).copy().withColor(PALE), w));
            lines.add(FormattedCharSequence.EMPTY);
            lines.addAll(font.split(t("pick"), w));
            if (subject.worldly) {
                lines.add(FormattedCharSequence.EMPTY);
                lines.addAll(font.split(t("hint"), w));
            }
        } else {
            for (Component line : answer.lines()) lines.addAll(font.split(line, w));
            if (answer.door()) {
                lines.add(FormattedCharSequence.EMPTY);
                lines.addAll(font.split(t("todoor").copy().withColor(0x8FA6FF), w));
            }
        }
        int fit = (bottom - y) / 10;
        textScroll = Mth.clamp(textScroll, 0, Math.max(0, lines.size() - fit));
        for (int i = 0; i < fit && i + textScroll < lines.size(); i++) g.drawString(font, lines.get(i + textScroll), x, y + i * 10, DIM, false);
    }

    /** A topaz on a silver chain, as Klein's spirit pendulum. */
    private static void pendulum(GuiGraphics g, float x, float y, int length) {
        float t = (Util.getMillis() % 1_000_000L) / 1000f;
        float swing = 0.5f * Mth.sin(t * 3.1f), turn = 0.12f * Mth.sin(t * 1.3f);
        g.pose().pushPose();
        g.pose().translate(x, y, 50);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotation(swing + turn));
        for (int i = 0; i < length; i += 3) g.fill(0, i, 1, i + 2, 0xFFB9C1D0);
        g.pose().translate(0.5f, length + 5, 0);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(45));
        g.fill(-5, -5, 5, 5, 0xFF6B4A12);
        g.fillGradient(-4, -4, 4, 4, 0xFFFFD98A, 0xFFC98A24);
        g.pose().popPose();
    }

    private ItemStack icon(String key) {
        if (subject != Subject.VEINS && subject != Subject.POTIONS) return ItemStack.EMPTY;
        ResourceLocation id = ResourceLocation.tryParse(key);
        var item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        return item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    private String trim(String text, int room) {
        return font.width(text) <= room ? text : font.plainSubstrByWidth(text, Math.max(4, room - 6)) + "...";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
