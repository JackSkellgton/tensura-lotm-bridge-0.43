package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.club.ClubJobs;
import com.mcslop.tensuralotm.club.ClubJobs.Job;
import com.mcslop.tensuralotm.club.Member;
import com.mcslop.tensuralotm.club.Member.State;
import com.mcslop.tensuralotm.club.MemberEntity;
import com.mcslop.tensuralotm.club.TarotClub;
import com.mcslop.tensuralotm.link.CastleDivination;
import de.jakob.lotm.util.BeyonderData;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The Tarot Club: everyone at the table on the left, the one picked on the right with what they think of their master and
 * what can be done with them. "Send on a task" turns the right side into the list of tasks, with the chance and the time.
 */
public class TarotClubScreen extends Screen {
    private static final ResourceLocation FOG = TensuraLotm.id("textures/misc/gray_fog.png");
    private static final int H = 232, SIDE = 126, ROW = 20, LINE = 11;
    private static final int PALE = 0xFFE4E9F5, DIM = 0xFF8C95A8, GOLD = 0xFFE0C070, CRIMSON = 0xFFD0605C;

    private TarotClub.View shown;
    private CompoundTag club = new CompoundTag();
    private final List<Member> members = new ArrayList<>();
    private List<String> places = List.of();
    /** Who is at the table now. */
    private java.util.Set<String> seated = java.util.Set.of();
    private final List<Component> said = new ArrayList<>();
    private UUID picked;
    private long opened;
    private int left, top, wide, scroll, saidScroll;

    private boolean tasks;
    private Job job = Job.INGREDIENTS;
    private String pathway = "", key = "";
    private int sequence = 9, keyScroll;
    private EditBox search;

    public TarotClubScreen() {
        super(Component.translatable("tensuralotm.club.screen"));
        read();
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("tensuralotm.club." + key, args);
    }

    // ---- what the server said -------------------------------------------------------------------------------------------
    private void read() {
        TarotClub.View view = TarotClub.clientView;
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (view == null || view == shown || level == null) return;
        shown = view;
        club = view.club();
        opened = level.getGameTime();
        members.clear();
        for (Tag m : club.getList("Members", Tag.TAG_COMPOUND)) members.add(Member.load((CompoundTag) m, level.registryAccess()));
        seated = club.getList("Here", Tag.TAG_STRING).stream().map(Tag::getAsString).collect(java.util.stream.Collectors.toSet());
        if (club.contains("Places")) places = club.getList("Places", Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
        if (club.hasUUID("Focus")) picked = club.getUUID("Focus");
        if (!view.said().isEmpty()) {
            said.clear();
            said.addAll(view.said());
            saidScroll = 0;
        }
        if (pathway.isEmpty()) {
            pathway = club.getString("Pathway").isEmpty() ? BeyonderData.implementedPathways.getFirst() : club.getString("Pathway");
            sequence = Mth.clamp(club.getInt("Sequence") - 1, 3, 9);
        }
        Member m = member();
        if (m == null && !members.isEmpty()) picked = members.getLast().id;
        if (m != null && m.state == State.JOB) tasks = false;
        if (minecraft != null) rebuildWidgets();
    }

    private Member member() {
        for (Member m : members) if (m.id.equals(picked)) return m;
        return null;
    }

    private long now() {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        return club.getLong("Now") + (level == null ? 0 : level.getGameTime() - opened);
    }

    private void act(String op, String arg, String key) {
        Member m = member();
        PacketDistributor.sendToServer(new TarotClub.Act(op, m == null ? "" : m.id.toString(), arg, key));
    }

    // ---- buttons ----------------------------------------------------------------------------------------------------------
    private int rightX() {
        return left + SIDE + 10;
    }

    private int rightW() {
        return left + wide - 8 - rightX();
    }

    @Override
    protected void init() {
        wide = Math.min(width - 12, 410);
        left = (width - wide) / 2;
        top = Math.max(2, (height - H) / 2);
        search = null;
        boolean castle = club.getBoolean("Castle");
        button("pull", left + 6, top + H - 42, SIDE - 4, castle, () -> act("pull", "", ""));
        boolean gathered = club.getLong("Gathered") == club.getLong("Today");
        boolean meeting = castle && club.getLong("Meeting") > now();
        if (meeting) button("end_gathering", left + 6, top + H - 23, SIDE - 4, true, () -> act("end", "", ""));
        else if (gathered) button("force", left + 6, top + H - 23, SIDE - 4, castle, () -> act("force", "", ""));
        else button("gathering", left + 6, top + H - 23, SIDE - 4, castle, () -> act("gather", "", ""));
        Member m = member();
        if (m == null) return;
        if (tasks) taskButtons(m);
        else memberButtons(m);
    }

    private Button button(String key, int x, int y, int w, boolean active, Runnable press) {
        Button b = Button.builder(t("button." + key), x1 -> press.run()).bounds(x, y, w, 17)
                .tooltip(Tooltip.create(t("button." + key + ".tip", club.getInt("Cost")))).build();
        b.active = active;
        return addRenderableWidget(b);
    }

    private void memberButtons(Member m) {
        int x = rightX(), w = (rightW() - 8) / 3, y = top + 104;
        boolean here = m.state == State.FOLLOW || seated.contains(m.id.toString());
        long today = club.getLong("Today");
        button("talk", x, y, w, here && m.heard != today, () -> act("talk", "", ""));
        button("gift", x + w + 4, y, w, here, () -> act("gift", "", ""));
        button("awe", x + 2 * (w + 4), y, w, here && m.awed != today, () -> act("awe", "", ""));
        y += 19;
        if (!m.member()) {
            button("invite", x, y, 2 * w + 4, here, () -> act("invite", "", ""));
            button("send_back", x + 2 * (w + 4), y, w, true, () -> act("away", "", ""));
            return;
        }
        boolean free = m.state == State.CASTLE || m.state == State.FOLLOW;
        button("task", x, y, w, free && m.haul.isEmpty(), () -> {
            tasks = true;
            key = "";
            rebuildWidgets();
        });
        if (m.state == State.FOLLOW) button("home", x + w + 4, y, w, true, () -> act("home", "", ""));
        else button("follow", x + w + 4, y, w, m.state == State.CASTLE, () -> act("follow", "", ""));
        button("collect", x + 2 * (w + 4), y, w, here && !m.haul.isEmpty(), () -> act("collect", "", ""));
        y += 19;
        if (m.state == State.FOLLOW) {
            int s = (rightW() - 20) / 6;
            String[] orders = {"come", "stay", "wander", "protect", "aggressive", "passive"};
            for (int i = 0; i < orders.length; i++) {
                String order = orders[i];
                boolean on = switch (order) {
                    case "come" -> !m.stay && !m.wander;
                    case "stay" -> m.stay;
                    case "wander" -> m.wander;
                    case "protect" -> m.behaviour == 3;
                    case "aggressive" -> m.behaviour == 2;
                    default -> m.behaviour == 1;
                };
                button(order, x + i * (s + 4), y, s, !on, () -> {
                    if (order.equals("come")) act("follow", "", "");
                    else act("behave", order, "");
                });
            }
        } else {
            button("release", x + 2 * (w + 4), y, w, true, () -> act("away", "", ""));
        }
    }

    private void taskButtons(Member m) {
        int x = rightX(), w = (rightW() - 12) / 4, y = top + 24;
        for (int i = 0; i < Job.values().length; i++) {
            Job j = Job.values()[i];
            button("job." + j.id(), x + (i % 4) * (w + 4), y + (i / 4) * 19, w, j != job, () -> {
                job = j;
                key = "";
                keyScroll = 0;
                rebuildWidgets();
            });
        }
        y += 42;
        if (job.potion()) {
            sequence = Mth.clamp(sequence, ClubJobs.best(m, job), 9);
            turner(x, y, rightW(), () -> turnPathway(-1), () -> turnPathway(1));
            turner(x, y + 19, rightW(), () -> turnSequence(m, -1), () -> turnSequence(m, 1));
        } else if (job == Job.SCOUT) {
            search = addRenderableWidget(new EditBox(font, x, y, rightW(), 13, t("search")));
            search.setHint(t("search").copy().withColor(0x66708A));
            search.setMaxLength(60);
            search.setResponder(s -> keyScroll = 0);
        }
        Button send = button("send", x, top + H - 23, (rightW() - 4) * 2 / 3, true, () -> {
            act("job", job.id(), target());
            tasks = false;
            rebuildWidgets();
        });
        send.active = ClubJobs.valid(m, job, target());
        button("back", x + (rightW() - 4) * 2 / 3 + 4, top + H - 23, (rightW() - 4) / 3, true, () -> {
            tasks = false;
            rebuildWidgets();
        });
    }

    private void turner(int x, int y, int w, Runnable less, Runnable more) {
        addRenderableWidget(Button.builder(Component.literal("<"), b -> less.run()).bounds(x, y, 17, 17).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> more.run()).bounds(x + w - 17, y, 17, 17).build());
    }

    private void turnPathway(int by) {
        List<String> all = BeyonderData.implementedPathways;
        pathway = all.get(Math.floorMod(all.indexOf(pathway) + by, all.size()));
        rebuildWidgets();
    }

    private void turnSequence(Member m, int by) {
        int best = ClubJobs.best(m, job);
        sequence = best + Math.floorMod(sequence - best + by, 10 - best);
        rebuildWidgets();
    }

    /** What the task is after, as the server wants to hear it. */
    private String target() {
        return job.potion() ? pathway + ":" + sequence : job.keyed() ? key : "";
    }

    /** What can be picked for ores and places. */
    private List<String> keys() {
        if (job == Job.ORES) return ClubJobs.ores();
        if (job != Job.SCOUT) return List.of();
        String word = search == null ? "" : search.getValue().trim().toLowerCase(Locale.ROOT);
        return word.isEmpty() ? places : places.stream().filter(p -> (p + " " + place(p)).toLowerCase(Locale.ROOT).contains(word)).toList();
    }

    private static String place(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id.split("@")[0]);          // "structure@world"
        return rl == null ? id : CastleDivination.placeName(rl);
    }

    private int keysY() {
        return top + 24 + 42 + (job == Job.SCOUT ? 17 : 0);
    }

    private int keyRows() {
        return (top + H - 58 - keysY()) / LINE;
    }

    // ---- mouse ------------------------------------------------------------------------------------------------------------
    private int listRows() {
        return (H - 24 - 46) / ROW;
    }

    private void click() {
        if (minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2f));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int row = Mth.floor((my - top - 24) / ROW);
        if (mx >= left + 5 && mx < left + SIDE + 2 && row >= 0 && row < listRows() && row + scroll < members.size()) {
            picked = members.get(row + scroll).id;
            tasks = false;
            click();
            rebuildWidgets();
            return true;
        }
        if (tasks && !job.potion() && job.keyed()) {
            int i = Mth.floor((my - keysY()) / LINE);
            List<String> keys = keys();
            if (mx >= rightX() && mx < rightX() + rightW() && i >= 0 && i < keyRows() && i + keyScroll < keys.size()) {
                key = keys.get(i + keyScroll);
                click();
                String typed = search == null ? "" : search.getValue();
                int at = keyScroll;
                rebuildWidgets();
                if (search != null) search.setValue(typed);
                keyScroll = at;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int by = dy > 0 ? -1 : 1;
        if (mx < rightX()) scroll = Mth.clamp(scroll + by, 0, Math.max(0, members.size() - listRows()));
        else if (tasks) keyScroll = Mth.clamp(keyScroll + by * 3, 0, Math.max(0, keys().size() - keyRows()));
        else saidScroll = Math.max(0, saidScroll + by);
        return true;
    }

    @Override
    public void tick() {
        read();
        // a task, a rest or a guest's patience has run out: ask again
        if (minecraft != null && minecraft.level != null && minecraft.level.getGameTime() % 40 == 0
                && members.stream().anyMatch(m -> m.until > 0 && now() > m.until + 20)) act("sync", "", "");
    }

    // ---- drawing -----------------------------------------------------------------------------------------------------------
    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        renderTransparentBackground(g);
        g.fill(left - 2, top - 2, left + wide + 2, top + H + 2, 0xFF9AA3B5);
        g.fill(left - 1, top - 1, left + wide + 1, top + H + 1, 0xFF0B0D12);
        g.fillGradient(left, top, left + wide, top + H, 0xFA1B1F29, 0xFA0B0D12);
        float t = (Util.getMillis() % 512_000L) / 1000f;
        g.enableScissor(left, top, left + wide, top + H);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.setColor(1f, 1f, 1f, 0.13f);
        g.blit(FOG, left, top, 0, t * 5f, t * 2f, wide, H, 256, 256);
        g.setColor(1f, 1f, 1f, 1f);
        g.disableScissor();
        g.fillGradient(left + 1, top + 1, left + wide - 1, top + 18, 0xC03A4152, 0x003A4152);
        g.fill(left + SIDE + 5, top + 22, left + SIDE + 6, top + H - 6, 0x509AA3B5);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        g.drawString(font, title, left + 8, top + 7, PALE);
        Component count = t("count", members.stream().filter(Member::member).count(), club.getInt("Max"), club.getInt("Believers"));
        g.drawString(font, count, left + wide - 8 - font.width(count), top + 7, DIM, false);

        scroll = Mth.clamp(scroll, 0, Math.max(0, members.size() - listRows()));
        for (int i = 0; i < listRows() && i + scroll < members.size(); i++) {
            Member m = members.get(i + scroll);
            int y = top + 24 + i * ROW;
            boolean on = m.id.equals(picked), hover = mx >= left + 5 && mx < left + SIDE + 2 && my >= y && my < y + ROW - 2;
            g.fill(left + 5, y, left + SIDE + 2, y + ROW - 2, on ? 0xC04A5268 : hover ? 0x90343B4C : 0x501E2330);
            if (on) g.fill(left + 5, y, left + 7, y + ROW - 2, CRIMSON);
            face(g, m, left + 9, y + 1, 16);
            g.drawString(font, trim(m.name, SIDE - 30), left + 28, y + 1, on ? 0xFFFFFFFF : PALE, false);
            Component under = m.member() ? t("card." + m.card) : t("state.guest");
            g.drawString(font, trim(under.getString(), SIDE - 42), left + 28, y + 10, m.member() ? GOLD : DIM, false);
            int dot = switch (m.state) {
                case GUEST -> 0xFF9AA3B5;
                case CASTLE -> m.haul.isEmpty() ? 0xFF7FC58A : 0xFFE0C070;
                case FOLLOW -> 0xFF6FA8FF;
                case JOB -> 0xFFB98CFF;
                case REST -> 0xFFD0605C;
            };
            g.fill(left + SIDE - 5, y + 11, left + SIDE - 1, y + 15, dot);
        }
        if (members.isEmpty()) g.drawWordWrap(font, t("empty"), left + 8, top + 28, SIDE - 8, DIM);

        Member m = member();
        if (m == null) {
            g.drawWordWrap(font, t("about"), rightX(), top + 28, rightW(), DIM);
            speech(g, top + 166);
        } else if (tasks) {
            task(g, m, mx, my);
        } else {
            person(g, m, mx, my);
        }
    }

    private void person(GuiGraphics g, Member m, int mx, int my) {
        int x = rightX(), w = rightW(), y = top + 24;
        face(g, m, x, y, 32);
        int tx = x + 38;
        g.drawString(font, m.name, tx, y, 0xFFFFFFFF);
        Component line = m.member() ? t("card." + m.card) : t("state.guest");
        g.drawString(font, line, tx, y + 11, m.member() ? GOLD : DIM, false);
        var info = BeyonderData.pathwayInfos.get(m.pathway);
        int color = info == null ? PALE : readable(info.color());
        g.drawString(font, trim(t("rank", m.sequence, BeyonderData.getSequenceName(m.pathway, m.sequence),
                info == null ? m.pathway : info.getName()).getString(), w - 38), tx, y + 22, color, false);
        if (m.member()) {
            Component leads = m.led > 0 ? t("leads", m.led, m.flock) : t("flock", m.flock);
            int lx = x + w - font.width(leads);
            g.drawString(font, leads, lx, y + 11, DIM, false);
            if (mx >= lx && mx < x + w && my >= y + 10 && my < y + 20) g.renderTooltip(font, font.split(t("leader." + ClubJobs.leader(m.pathway), ClubJobs.mayLead(m)), 190), mx, my);
        }
        Component temper = t("temper." + m.temper.id());
        g.drawString(font, temper, x + w - font.width(temper), y, DIM, false);

        y = top + 60;
        int third = (w - 12) / 3;
        bar(g, "trust", m.trust / 100f, x, y, third, 0xFF7FC58A, m.member() ? -1 : TarotClub.JOIN_TRUST / 100f);
        bar(g, "fear", m.fear / 100f, x + third + 6, y, third, 0xFFD0605C, m.member() ? -1 : TarotClub.JOIN_FEAR / 100f);
        bar(g, "digestion", m.digestion, x + 2 * (third + 6), y, third, 0xFFB98CFF, -1);

        y = top + 82;
        Component state = t(m.state == State.CASTLE && !seated.contains(m.id.toString()) ? "state.free" : m.state == State.CASTLE && m.loyal() ? "state.loyal" : "state." + m.state.id());
        if (m.state == State.JOB) {
            Job job = Job.of(m.job);
            if (job != null) state = t("doing." + job.id(), what(job, m.key));
        } else if (m.state == State.FOLLOW) {
            state = t("state.follow").copy().append(", ").append(t("button." + (m.stay ? "stay" : m.wander ? "wander" : "come")).copy().append(", ")
                    .append(t("button." + (m.behaviour == 1 ? "passive" : m.behaviour == 2 ? "aggressive" : m.behaviour == 3 ? "protect" : "neutral"))));
        }
        g.drawString(font, trim(state.getString(), w - 60), x, y, PALE, false);
        if (m.until > 0) {
            String clock = clock(m.until - now());
            g.drawString(font, clock, x + w - font.width(clock), y, DIM, false);
            float part = m.until <= m.began ? 1 : Mth.clamp((float) (now() - m.began) / (m.until - m.began), 0, 1);
            g.fill(x, y + 11, x + w, y + 13, 0x60343B4C);
            g.fill(x, y + 11, x + (int) (w * part), y + 13, m.state == State.JOB ? 0xFFB98CFF : CRIMSON);
        } else if (!m.haul.isEmpty()) {
            for (int i = 0; i < Math.min(8, m.haul.size()); i++) {
                ItemStack stack = m.haul.get(i);
                int ix = x + w - 17 * (Math.min(8, m.haul.size()) - i), iy = y - 3;
                g.renderItem(stack, ix, iy);
                g.renderItemDecorations(font, stack, ix, iy);
                if (mx >= ix && mx < ix + 16 && my >= iy && my < iy + 16) g.renderTooltip(font, stack, mx, my);
            }
        }
        speech(g, top + 164);
    }

    /** What was last said and done. */
    private void speech(GuiGraphics g, int y) {
        int x = rightX(), w = rightW(), bottom = top + H - 6;
        g.fill(x - 2, y, x + w + 2, bottom, 0x70060810);
        List<FormattedCharSequence> lines = new ArrayList<>();
        if (said.isEmpty()) lines.addAll(font.split(t("hint"), w - 4));
        for (Component line : said) lines.addAll(font.split(line, w - 4));
        int fit = (bottom - y - 4) / 10;
        saidScroll = Mth.clamp(saidScroll, 0, Math.max(0, lines.size() - fit));
        for (int i = 0; i < fit && i + saidScroll < lines.size(); i++) g.drawString(font, lines.get(i + saidScroll), x + 2, y + 4 + i * 10, DIM, false);
    }

    private void task(GuiGraphics g, Member m, int mx, int my) {
        int x = rightX(), w = rightW(), y = top + 66;
        if (job.potion()) {
            var info = BeyonderData.pathwayInfos.get(pathway);
            centered(g, info == null ? pathway : info.getName(), x, y + 5, w, info == null ? PALE : readable(info.color()));
            centered(g, t("rank_of", sequence, BeyonderData.getSequenceName(pathway, sequence)).getString(), x, y + 24, w, PALE);
            g.drawWordWrap(font, t("job." + job.id()), x, y + 44, w, DIM);
        } else if (job.keyed()) {
            List<String> keys = keys();
            int rows = keyRows();
            keyScroll = Mth.clamp(keyScroll, 0, Math.max(0, keys.size() - rows));
            for (int i = 0; i < rows && i + keyScroll < keys.size(); i++) {
                String k = keys.get(i + keyScroll);
                int ky = keysY() + i * LINE;
                boolean on = k.equals(key), hover = mx >= x && mx < x + w && my >= ky && my < ky + LINE;
                if (on || hover) g.fill(x, ky, x + w, ky + LINE, on ? 0xC04A5268 : 0x60343B4C);
                g.drawString(font, trim(what(job, k).getString(), w - 70), x + 3, ky + 2, on ? 0xFFFFFFFF : PALE, false);
                String from = k.split("@")[0].contains(":") && !k.startsWith("minecraft:") ? k.substring(0, k.indexOf(':')) : "";
                if (!from.isEmpty()) g.drawString(font, from, x + w - 4 - font.width(from), ky + 2, DIM, false);
            }
            if (keys.isEmpty()) g.drawWordWrap(font, t("nothing_here"), x + 2, keysY() + 3, w, DIM);
        } else {
            g.drawWordWrap(font, t("job." + job.id()), x, y, w, DIM);
        }
        int by = top + H - 48;
        g.fill(x - 2, by - 3, x + w + 2, by + 21, 0x70060810);
        if (!ClubJobs.valid(m, job, target())) {
            g.drawWordWrap(font, t(job == Job.ACT ? "screen_digested" : job.potion() ? "screen_cannot" : "screen_pick"), x + 2, by, w - 4, DIM);
            return;
        }
        double chance = ClubJobs.chance(m, job, target());
        int color = chance >= 0.75 ? 0xFF7FC58A : chance >= 0.5 ? GOLD : CRIMSON;
        g.drawString(font, t("chance", Math.round(chance * 100)), x + 2, by, color, false);
        String time = clock(ClubJobs.ticks(m, job, target(), club.getDouble("Minutes")));
        g.drawString(font, time, x + w - 2 - font.width(time), by, PALE, false);
        boolean deadly = job == Job.CHARACTERISTIC && chance < 0.6;
        g.drawString(font, trim(t(deadly ? "risk.deadly" : job.danger >= 0.4 ? "risk.high" : job.danger > 0 ? "risk.low" : "risk.none").getString(), w - 4),
                x + 2, by + 10, deadly ? CRIMSON : DIM, false);
    }

    private Component what(Job job, String key) {
        if (job.potion()) return Component.literal(BeyonderData.getSequenceName(ClubJobs.pathwayOf(key), ClubJobs.sequenceOf(key)));
        if (job == Job.ORES) return BuiltInRegistries.ITEM.get(ResourceLocation.parse(key)).getDescription();
        return Component.literal(place(key));
    }

    private void centered(GuiGraphics g, String text, int x, int y, int w, int color) {
        text = trim(text, w - 40);
        g.drawString(font, text, x + (w - font.width(text)) / 2, y, color, false);
    }

    /** The bar, and a mark where a guest would join. */
    private void bar(GuiGraphics g, String what, float value, int x, int y, int w, int color, float mark) {
        g.drawString(font, t("bar." + what), x, y, DIM, false);
        String n = Math.round(value * 100) + (what.equals("digestion") ? "%" : "");
        g.drawString(font, n, x + w - font.width(n), y, PALE, false);
        g.fill(x, y + 10, x + w, y + 14, 0xFF11141C);
        g.fill(x, y + 10, x + (int) (w * Mth.clamp(value, 0, 1)), y + 14, color);
        if (mark > 0) g.fill(x + (int) (w * mark), y + 9, x + (int) (w * mark) + 1, y + 15, 0xFFFFFFFF);
    }

    private static void face(GuiGraphics g, Member m, int x, int y, int size) {
        ResourceLocation skin = ResourceLocation.fromNamespaceAndPath("lotmcraft", "textures/entity/" + (m.skin.contains("/") ? m.skin : "npc/" + m.skin) + ".png");
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF0B0D12);
        g.blit(skin, x, y, size, size, 8, 8, 8, 8, 64, 64);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blit(skin, x, y, size, size, 40, 8, 8, 8, 64, 64);
        // a guest's face is still in the fog
        if (!m.member()) g.fill(x, y, x + size, y + size, 0x709AA3B5);
    }

    /** Some pathways are nearly black on a dark page. */
    private static int readable(int c) {
        float r = c >> 16 & 255, green = c >> 8 & 255, b = c & 255;
        float light = Math.max(r, Math.max(green, b)) * 0.4f + (r + green + b) * 0.2f, lift = light < 150 ? (150 - light) / 255f : 0;
        return 0xFF000000 | (int) Mth.lerp(lift, r, 255) << 16 | (int) Mth.lerp(lift, green, 255) << 8 | (int) Mth.lerp(lift, b, 255);
    }

    private static String clock(long ticks) {
        long s = Math.max(0, ticks / 20);
        return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }

    private String trim(String text, int room) {
        return font.width(text) <= room ? text : font.plainSubstrByWidth(text, Math.max(4, room - 6)) + "...";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
