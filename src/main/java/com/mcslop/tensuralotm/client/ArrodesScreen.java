package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.artifact.ArtifactItems;
import com.mcslop.tensuralotm.artifact.ArtifactNet;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Introspecting Arrodes: everything she can be asked, by subject (a click asks it, or puts it in the box when a name is
 * still missing), a box for questions of your own, what she said, and whether she floats beside you.
 */
public class ArrodesScreen extends Screen {
    private static final int W = 356, H = 226, SIDE = 92;
    private static final int PALE = 0xFFDCE8FF, DIM = 0xFF8E9DB8;

    private record Subject(String key, String... questions) {}

    /** A question ending in "..." still needs a name, so it goes to the box. */
    private static final Subject[] SUBJECTS = {
            new Subject("you", "What is my Sequence and digestion?", "What are my unique skills?", "What is my race?", "How much EP do I have?",
                    "Who are my anchors?"),
            new Subject("places", "Where is the nearest village?", "Where is the nearest stronghold?", "Where is the nearest cherry grove?",
                    "Where is the nearest boss?", "Where is the nearest ..."),
            new Subject("seek", "Where is the nearest diamond ore?", "Where is the nearest ancient debris?", "Where is the nearest villager?",
                    "Where is the player ...", "Where is the nearest ..."),
            new Subject("weakness", "What is its weakness?", "What is the weakness of the nearest zombie?", "What is the weakness of ...",
                    "How do I kill ..."),
            new Subject("potions", "What is the formula of the Seer potion?", "What is the formula of the Apprentice potion?",
                    "What is the formula of the ... potion?"),
            new Subject("others", "What are the skills of ...", "What is the race of ...", "How much EP has ..."),
            new Subject("sky", "When will it rain?", "When is the moon full?")};

    private static int subject;
    private int left, top, scroll, knownLines;
    private EditBox box;
    private Button floats;

    public ArrodesScreen() {
        super(Component.translatable("item.tensuralotm.arrodes"));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        String typed = box == null ? "" : box.getValue();
        box = new EditBox(font, left + SIDE + 8, top + H - 22, W - SIDE - 60, 14, Component.translatable("tensuralotm.arrodes.screen.hint"));
        box.setMaxLength(200);
        box.setHint(Component.translatable("tensuralotm.arrodes.screen.hint").withColor(0x66738A));
        box.setValue(typed);
        addRenderableWidget(box);
        setInitialFocus(box);
        addRenderableWidget(Button.builder(Component.translatable("tensuralotm.arrodes.screen.ask"), b -> ask(box.getValue(), false))
                .bounds(left + W - 48, top + H - 24, 40, 18).build());
        floats = addRenderableWidget(Button.builder(Component.empty(), b -> send("arrodes_float", ""))
                .bounds(left + 8, top + H - 48, SIDE - 12, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("tensuralotm.arrodes.screen.mirror"), b -> {
            onClose();
            send("arrodes_mirror", "");
        }).bounds(left + 8, top + H - 70, SIDE - 12, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("tensuralotm.arrodes.screen.lightning"), b -> {
            onClose();
            send("arrodes_lightning", "");
        }).bounds(left + 8, top + H - 26, SIDE - 12, 18).build());
    }

    private static void send(String action, String arg) {
        PacketDistributor.sendToServer(new ArtifactNet.Act(action, arg));
    }

    /** A listed question, or the player's own words (which may be the answer she waits for). */
    private void ask(String text, boolean listed) {
        text = text.trim();
        if (text.isEmpty()) return;
        send(listed ? "arrodes_ask" : "arrodes_say", text.length() > 200 ? text.substring(0, 200) : text);
        if (!listed) box.setValue("");
        scroll = 0;
    }

    private boolean afloat() {
        return minecraft != null && minecraft.player != null && ArtifactNet.FLOATING.containsKey(minecraft.player.getId());
    }

    private int tabsX() {
        return left + SIDE + 8;
    }

    private Component tabName(int i) {
        return Component.translatable("tensuralotm.arrodes.subject." + SUBJECTS[i].key());
    }

    /** Space around a tab's name: as much as leaves all tabs inside the panel. */
    private int tabPad() {
        int names = 0;
        for (int i = 0; i < SUBJECTS.length; i++) names += font.width(tabName(i)) + 1;
        return Mth.clamp((left + W - 6 - tabsX() - names) / SUBJECTS.length, 2, 8);
    }

    private int tabAt(double mx, double my) {
        int x = tabsX(), y = top + 22, pad = tabPad();
        for (int i = 0; i < SUBJECTS.length; i++) {
            int w = font.width(tabName(i)) + pad;
            if (mx >= x && mx < x + w && my >= y && my < y + 13) return i;
            x += w + 1;
        }
        return -1;
    }

    private int questionAt(double mx, double my) {
        int y = top + 39;
        if (mx < tabsX() || mx >= left + W - 8) return -1;
        int i = Mth.floor((my - y) / 11);
        return i >= 0 && i < SUBJECTS[subject].questions().length ? i : -1;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int tab = tabAt(mx, my), q = questionAt(mx, my);
        if (button == 0 && (tab >= 0 || q >= 0)) {
            if (minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
            if (tab >= 0) {
                subject = tab;
            } else {
                String text = SUBJECTS[subject].questions()[q];
                int gap = text.indexOf("...");
                if (gap < 0) {
                    ask(text, true);
                } else {
                    box.setValue(text.replace("...", ""));
                    box.moveCursorTo(gap, false);
                }
            }
            setFocused(box);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && box.isFocused()) {
            ask(box.getValue(), false);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll = Math.max(0, scroll + (dy > 0 ? 2 : -2));
        return true;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        renderTransparentBackground(g);
        g.fill(left - 2, top - 2, left + W + 2, top + H + 2, 0xFF8FA3C4);
        g.fill(left - 1, top - 1, left + W + 1, top + H + 1, 0xFF0A0E18);
        g.fillGradient(left, top, left + W, top + H, 0xFA141C2E, 0xFA0A0E18);
        g.fillGradient(left + 1, top + 1, left + W - 1, top + 20, 0xFF2B3A5A, 0x002B3A5A);
        g.fill(left + SIDE + 1, top + 22, left + SIDE + 2, top + H - 8, 0x508FA3C4);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        boolean afloat = afloat();
        floats.setMessage(Component.translatable("tensuralotm.arrodes.screen." + (afloat ? "rest" : "follow")));
        super.render(g, mx, my, partial);
        g.drawString(font, title, left + 8, top + 7, PALE);
        Component grade = Component.translatable("tensuralotm.arrodes.grade");
        g.drawString(font, grade, left + W - 8 - font.width(grade), top + 7, DIM);

        // the mirror, breathing
        float t = (Util.getMillis() % 1_000_000L) / 1000f;
        g.pose().pushPose();
        g.pose().translate(left + SIDE / 2f, top + 80 + Mth.sin(t * 1.7f) * 2.5f, 40);
        g.pose().scale(5f, 5f, 1f);
        g.renderItem(new ItemStack(ArtifactItems.ARRODES.get()), -8, -8);
        g.pose().popPose();
        int y = top + 132;
        for (FormattedCharSequence line : font.split(Component.translatable("tensuralotm.arrodes.screen." + (afloat ? "afloat" : "resting")), SIDE - 14)) {
            g.drawString(font, line, left + 8, y, DIM, false);
            y += 9;
        }

        // what she can be asked
        int x = tabsX(), hoverTab = tabAt(mx, my), hover = questionAt(mx, my), pad = tabPad();
        for (int i = 0; i < SUBJECTS.length; i++) {
            Component name = tabName(i);
            int w = font.width(name) + pad;
            g.fill(x, top + 22, x + w, top + 35, i == subject ? 0xFF3C5584 : i == hoverTab ? 0xFF26365A : 0xFF18223A);
            g.drawString(font, name, x + pad / 2, top + 25, i == subject ? 0xFFFFFFFF : DIM, false);
            x += w + 1;
        }
        String[] questions = SUBJECTS[subject].questions();
        for (int i = 0; i < questions.length; i++) {
            g.drawString(font, (i == hover ? "> " : "· ") + questions[i], tabsX(), top + 41 + i * 11, i == hover ? 0xFFFFFFFF : 0xFFB9CBEA, false);
        }

        // what was said
        int bottom = top + H - 28, start = top + 100, room = W - SIDE - 18;
        g.fill(tabsX() - 2, start - 2, left + W - 6, bottom, 0x80060912);
        List<FormattedCharSequence> lines = new ArrayList<>();
        List<Integer> colours = new ArrayList<>();
        for (String said : List.copyOf(ArtifactNet.MIRROR_LOG)) {
            int colour = said.startsWith("✧") ? said.contains("asks:") ? 0xFFE7A6FF : PALE : DIM;
            for (FormattedCharSequence line : font.split(Component.literal(said), room)) {
                lines.add(line);
                colours.add(colour);
            }
        }
        if (lines.isEmpty()) {
            for (FormattedCharSequence line : font.split(Component.translatable("tensuralotm.arrodes.screen.rules"), room)) {
                lines.add(line);
                colours.add(DIM);
            }
        }
        if (knownLines != lines.size()) {
            knownLines = lines.size();
            scroll = 0;
        }
        int fit = (bottom - start) / 9;
        scroll = Math.min(scroll, Math.max(0, lines.size() - fit));
        int from = Math.max(0, lines.size() - fit - scroll);
        for (int i = 0; i < fit && from + i < lines.size(); i++) {
            g.drawString(font, lines.get(from + i), tabsX() + 1, start + i * 9, colours.get(from + i), false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
