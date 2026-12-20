package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.PathwayKinship;
import com.mcslop.tensuralotm.skill.UniquenessSkill;
import de.jakob.lotm.util.BeyonderData;
import de.jakob.lotm.util.ClientBeyonderCache;
import de.jakob.lotm.util.data.PathwayInfos;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Above the Gray Fog": what the bridge adds, to look up in the game. The chapters stand on the left, the page on the right.
 * <p>
 * Every text is tensuralotm.guide.&lt;page&gt; in the language file. In it a line that starts with "# " is a heading, one with
 * "* " a point, and {key:name} is replaced by whatever that key is bound to now. A page about another mod is only there when
 * the mod is.
 */
public final class GuidebookScreen extends Screen {
    private record Page(String id, String icon, String mod) {
        Component title() {
            return Component.translatable("tensuralotm.guide." + id + ".title");
        }
    }

    private record Chapter(String id, List<Page> pages) {}

    private static Page page(String id, String icon) {
        return new Page(id, icon, null);
    }

    private static final List<Chapter> BOOK = List.of(
            new Chapter("begin", List.of(
                    page("welcome", "tensuralotm:guidebook"),
                    page("menus", "minecraft:compass"),
                    page("slots", "minecraft:nether_star"))),
            new Chapter("power", List.of(
                    page("ladder", "minecraft:experience_bottle"),
                    page("kinship", "minecraft:enchanted_book"),
                    page("counters", "minecraft:shield"),
                    page("theft", "minecraft:ender_eye"),
                    page("marionettes", "minecraft:string"),
                    page("side", "minecraft:white_banner"),
                    page("laws", "minecraft:bell"),
                    page("minds", "minecraft:ender_pearl"),
                    page("uniques", "minecraft:nether_star"),
                    page("greater", "minecraft:blaze_powder"),
                    page("devour", "minecraft:slime_ball"))),
            new Chapter("mind", List.of(
                    page("anchors", "minecraft:lead"),
                    page("naming", "minecraft:name_tag"),
                    page("prayers", "minecraft:bell"),
                    page("awakening", "minecraft:golden_apple"),
                    page("lost", "minecraft:wither_skeleton_skull"))),
            new Chapter("fog", List.of(
                    page("races", "minecraft:player_head"),
                    page("castle", "minecraft:crying_obsidian"),
                    page("divining", "minecraft:spyglass"),
                    page("club", "minecraft:red_banner"),
                    page("aura", "minecraft:amethyst_shard"),
                    page("uniqueness", "minecraft:end_crystal"),
                    page("lord", "minecraft:dragon_head"))),
            new Chapter("artifacts", List.of(
                    page("keys", "minecraft:tripwire_hook"),
                    page("knell", "tensuralotm:death_knell"),
                    page("arrodes", "tensuralotm:arrodes"),
                    page("brooch", "tensuralotm:sun_brooch"),
                    page("bottle", "tensuralotm:poison_bottle"),
                    page("emblem", "tensuralotm:sun_emblem"),
                    page("vessel", "tensuralotm:blood_vessel"),
                    page("ashes", "tensuralotm:selena_ashes"),
                    page("puppet", "tensuralotm:antigonus_puppet"),
                    page("mirror", "tensuralotm:spirit_mirror"),
                    page("cores", "tensura:high_quality_magic_crystal"))),
            new Chapter("world", List.of(
                    page("bosses", "minecraft:bone"),
                    page("colossus", "minecraft:cracked_stone_bricks"),
                    page("labyrinth", "tensuralotm:labyrinth_gate"),
                    page("recipes", "minecraft:crafting_table"),
                    new Page("guild", "minecraft:writable_book", "tensura_guild"),
                    new Page("hunger", "minecraft:leather", "lotmmi"),
                    new Page("guns", "tensuralotm:silver_bullet_modifier", "irons_artifice"),
                    new Page("nightmare", "minecraft:netherite_axe", "trnightmare"))),
            new Chapter("operators", List.of(
                    page("commands", "minecraft:command_block"),
                    page("config", "minecraft:redstone_torch"))));

    private static final int GOLD = 0xffe3bd62, DIM = 0xff8d7c5a, INK = 0xffd9d2e6, VIOLET = 0xffb79cff;
    private static final int LIST = 128, ROW = 14;
    private static final Pattern KEY = Pattern.compile("\\{key:([^}]+)}");

    /** Where the reader left off; kept until the game is closed. */
    private static String open = "welcome";
    private static double listScroll;
    private double textScroll;

    private int left, top, wide, high;
    private final List<Row> rows = new ArrayList<>();
    private final List<Line> lines = new ArrayList<>();
    private int textHeight;

    /** One row of the list: a chapter's name, or a page. */
    private record Row(Component text, Page page, ItemStack icon) {}

    private record Line(FormattedCharSequence text, int x, int color, int height) {}

    public GuidebookScreen() {
        super(Component.translatable("item.tensuralotm.guidebook"));
    }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new GuidebookScreen());
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.8f));
    }

    /** Every page there is in this game, for tests and pictures. */
    static List<String> pages() {
        List<String> out = new ArrayList<>();
        for (Chapter c : BOOK) for (Page p : c.pages) if (p.mod == null || ModList.get().isLoaded(p.mod)) out.add(p.id);
        return out;
    }

    @Override
    protected void init() {
        wide = Math.min(430, width - 16);
        high = Math.min(250, height - 16);
        left = (width - wide) / 2;
        top = (height - high) / 2;
        rows.clear();
        for (Chapter c : BOOK) {
            rows.add(new Row(Component.translatable("tensuralotm.guide.chapter." + c.id), null, ItemStack.EMPTY));
            for (Page p : c.pages) {
                if (p.mod != null && !ModList.get().isLoaded(p.mod)) continue;
                var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(p.icon));
                rows.add(new Row(p.title(), p, new ItemStack(item == Items.AIR ? Items.BOOK : item)));
            }
        }
        if (rows.stream().noneMatch(r -> r.page != null && r.page.id.equals(open))) open = "welcome";
        scrollList(0);
        read(open);
    }

    // ---- the page -------------------------------------------------------------------------------------------------------------
    void read(String id) {
        boolean turned = !id.equals(open);
        open = id;
        lines.clear();
        textHeight = 0;
        if (turned) textScroll = 0;
        String text = Language.getInstance().getOrDefault("tensuralotm.guide." + id);
        for (String part : text.split("\n")) paragraph(withKeys(part));
        if (id.equals("kinship")) ownSkills();
        if (id.equals("uniqueness")) ownAuthority();
        scrollText(0);
    }

    private void paragraph(String text) {
        if (text.isEmpty()) gap(5);
        else if (text.startsWith("# ")) {
            gap(4);
            add(Component.literal(text.substring(2)), 0, GOLD);
            gap(1);
        } else if (text.startsWith("* ")) {
            int first = lines.size();
            add(Component.literal(text.substring(2)), 9, INK);
            if (lines.size() > first) lines.add(first, new Line(Component.literal("•").getVisualOrderText(), 1, GOLD, 0));
            gap(2);
        } else {
            add(Component.literal(text), 0, INK);
            gap(4);
        }
    }

    private void add(Component text, int indent, int color) {
        for (FormattedCharSequence s : font.split(text, textWidth() - indent)) {
            lines.add(new Line(s, indent, color, 10));
            textHeight += 10;
        }
    }

    private void gap(int height) {
        lines.add(new Line(FormattedCharSequence.EMPTY, 0, 0, height));
        textHeight += height;
    }

    private static String withKeys(String text) {
        Matcher m = KEY.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement("§d[" + keyName(m.group(1)) + "]§r"));
        return m.appendTail(out).toString();
    }

    private static String keyName(String name) {
        switch (name) {
            case "introspect": return ArtifactKeys.label(0).getString();
            case "left": return ArtifactKeys.label(1).getString();
            case "right": return ArtifactKeys.label(2).getString();
            default:
        }
        for (KeyMapping k : Minecraft.getInstance().options.keyMappings) {
            if (k.getName().equals(name)) return k.getTranslatedKeyMessage().getString();
        }
        return "?";
    }

    private static String pathway() {
        var p = Minecraft.getInstance().player;
        return p != null && ClientBeyonderCache.isBeyonder(p.getUUID()) ? ClientBeyonderCache.getPathway(p.getUUID()) : "";
    }

    /** The Tensura skills of the reader's own pathway, Sequence by Sequence; the ones they have reached in full colour. */
    private void ownSkills() {
        String pathway = pathway();
        var all = pathway.isEmpty() ? List.<PathwayKinship.Reward>of() : PathwayKinship.rewardsFor(pathway, 0);
        gap(4);
        if (all.isEmpty()) {
            add(Component.translatable("tensuralotm.guide.kinship.none"), 0, DIM);
            return;
        }
        add(Component.translatable("tensuralotm.guide.kinship.yours", UniquenessSkill.prettyPathway(pathway)), 0, color(pathway));
        gap(2);
        int mine = ClientBeyonderCache.getSequence(Minecraft.getInstance().player.getUUID());
        for (int seq = 9; seq >= 0; seq--) {
            List<String> names = new ArrayList<>();
            for (var r : all) {
                var skill = r.sequence() == seq ? PathwayKinship.skill(r.skill()) : null;
                if (skill != null && PathwayKinship.grantable(skill) && skill.getName() != null) names.add(skill.getName().getString());
            }
            if (names.isEmpty()) continue;
            lines.add(new Line(Component.literal("" + seq).getVisualOrderText(), 0, seq >= mine ? INK : DIM, 0));
            add(Component.literal(String.join(", ", names)), 14, seq >= mine ? INK : DIM);
        }
    }

    private void ownAuthority() {
        String key = "tensuralotm.uniqueness.authority." + pathway();
        if (pathway().isEmpty() || !Language.getInstance().has(key)) return;
        gap(4);
        add(Component.translatable("tensuralotm.guide.uniqueness.yours", Component.translatable(key)), 0, color(pathway()));
        gap(1);
        add(Component.translatable(key + ".description"), 0, INK);
    }

    private static int color(String pathway) {
        PathwayInfos info = BeyonderData.pathwayInfos.get(pathway);
        return info == null ? GOLD : 0xff000000 | UniquenessSkill.lighter(info.color());
    }

    // ---- drawing --------------------------------------------------------------------------------------------------------------
    private int textWidth() {
        return wide - LIST - 30;
    }

    private int textTop() {
        return top + 34;
    }

    private int textSpace() {
        return top + high - 10 - textTop();
    }

    private int listTop() {
        return top + 24;
    }

    private int listSpace() {
        return top + high - 8 - listTop();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fillGradient(left, top, left + wide, top + high, 0xf51a1426, 0xf5100c18);
        g.renderOutline(left, top, wide, high, DIM);
        g.renderOutline(left + 2, top + 2, wide - 4, high - 4, 0xff3a2f4d);
        for (int x : new int[]{left, left + wide - 5}) for (int y : new int[]{top, top + high - 5}) g.fill(x, y, x + 5, y + 5, GOLD);
        g.fill(left + LIST + 8, top + 8, left + LIST + 9, top + high - 8, 0xff4a3c62);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, getTitle(), left + LIST / 2 + 5, top + 9, GOLD);

        g.enableScissor(left + 4, listTop(), left + LIST + 6, listTop() + listSpace());
        int y = listTop() - (int) listScroll;
        Row under = rowAt(mouseX, mouseY);
        for (Row row : rows) {
            if (y > listTop() - ROW && y < listTop() + listSpace()) {
                if (row.page == null) {
                    g.drawString(font, row.text, left + 9, y + 4, DIM, false);
                } else {
                    boolean here = row.page.id.equals(open);
                    if (here || row == under) g.fill(left + 6, y, left + LIST + 5, y + ROW - 1, here ? 0x50b79cff : 0x28ffffff);
                    g.pose().pushPose();
                    g.pose().translate(left + 10, y + 1, 0);
                    g.pose().scale(0.7f, 0.7f, 1);
                    g.renderItem(row.icon, 0, 0);
                    g.pose().popPose();
                    g.drawString(font, font.plainSubstrByWidth(row.text.getString(), LIST - 26), left + 25, y + 3, here ? 0xffffffff : INK, false);
                }
            }
            y += ROW;
        }
        g.disableScissor();
        bar(g, left + LIST + 6, listTop(), listSpace(), rows.size() * ROW, listScroll);

        int x = left + LIST + 18;
        g.pose().pushPose();
        g.pose().translate(x, top + 10, 0);
        g.pose().scale(1.4f, 1.4f, 1);
        g.drawString(font, Component.translatable("tensuralotm.guide." + open + ".title"), 0, 0, VIOLET, true);
        g.pose().popPose();
        g.fill(x, top + 26, left + wide - 12, top + 27, DIM);
        g.enableScissor(x, textTop(), left + wide - 8, textTop() + textSpace());
        int ly = textTop() - (int) textScroll;
        for (Line line : lines) {
            if (ly > textTop() - 10 && ly < textTop() + textSpace()) g.drawString(font, line.text, x + line.x, ly, line.color, false);
            ly += line.height;
        }
        g.disableScissor();
        bar(g, left + wide - 7, textTop(), textSpace(), textHeight, textScroll);
    }

    private static void bar(GuiGraphics g, int x, int y, int space, int content, double scroll) {
        if (content <= space) return;
        int size = Math.max(12, space * space / content);
        int at = y + (int) ((space - size) * scroll / (content - space));
        g.fill(x, y, x + 2, y + space, 0x30ffffff);
        g.fill(x, at, x + 2, at + size, DIM);
    }

    // ---- reading --------------------------------------------------------------------------------------------------------------
    private Row rowAt(double mouseX, double mouseY) {
        if (mouseX < left + 4 || mouseX > left + LIST + 6 || mouseY < listTop() || mouseY >= listTop() + listSpace()) return null;
        int i = (int) ((mouseY - listTop() + (int) listScroll) / ROW);
        return i >= 0 && i < rows.size() && rows.get(i).page != null ? rows.get(i) : null;
    }

    private void scrollList(double by) {
        listScroll = Mth.clamp(listScroll + by, 0, Math.max(0, rows.size() * ROW - listSpace()));
    }

    private void scrollText(double by) {
        textScroll = Mth.clamp(textScroll + by, 0, Math.max(0, textHeight - textSpace()));
    }

    private void turnTo(String id) {
        if (id.equals(open)) return;
        read(id);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f));
    }

    /** The page before or after this one, and the list moved so that it can be seen. */
    private void turn(int by) {
        List<String> pages = pages();
        int i = Mth.clamp(pages.indexOf(open) + by, 0, pages.size() - 1);
        turnTo(pages.get(i));
        for (int r = 0; r < rows.size(); r++) {
            if (rows.get(r).page == null || !rows.get(r).page.id.equals(open)) continue;
            int y = r * ROW;
            if (y < listScroll + ROW) listScroll = y - ROW;
            if (y + 2 * ROW > listScroll + listSpace()) listScroll = y + 2 * ROW - listSpace();
        }
        scrollList(0);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Row row = button == 0 ? rowAt(mouseX, mouseY) : null;
        if (row == null) return super.mouseClicked(mouseX, mouseY, button);
        turnTo(row.page.id);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < left + LIST + 9) scrollList(-scrollY * ROW * 2);
        else scrollText(-scrollY * 20);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        switch (key) {
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_PAGE_DOWN -> turn(1);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_PAGE_UP -> turn(-1);
            case GLFW.GLFW_KEY_DOWN -> scrollText(20);
            case GLFW.GLFW_KEY_UP -> scrollText(-20);
            default -> {
                if (minecraft.options.keyInventory.matches(key, scan)) {
                    onClose();
                    return true;
                }
                return super.keyPressed(key, scan, modifiers);
            }
        }
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
