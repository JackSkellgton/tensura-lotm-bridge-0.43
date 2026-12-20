package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.link.PowerLooks;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The looks of the powers in link/ErrorPowers, link/EmperorPowers and link/PriestPowers, called from {@link PowerLooksRender}.
 * Error is a clock at night that goes wrong, the Black Emperor straight black lines with a cold blue edge, the Red Priest black smoke and blood red embers.
 */
public final class RuleLooksRender {
    private RuleLooksRender() {}

    /** White with a breath of night, the cold blue of the Emperor, blood and embers. */
    private static final float NIGHT_R = 0.66f, NIGHT_G = 0.78f, NIGHT_B = 1f, COLD_R = 0.26f, COLD_G = 0.46f, COLD_B = 1f, BLOOD_R = 0.95f, BLOOD_G = 0.10f, BLOOD_B = 0.07f, EMBER_G = 0.42f, EMBER_B = 0.12f;

    private static float smooth(float t) {
        return PowerLooksRender.smooth(t);
    }

    private static float hash(int i, int salt) {
        return PowerLooksRender.hash(i, salt);
    }

    private static BufferBuilder dark() {
        RenderSystem.setShaderTexture(0, PowerLooksRender.PUFF);
        RenderSystem.defaultBlendFunc();
        return CastleScenery.begin();
    }

    private static void line(BufferBuilder b, CastleScenery.Frame f, Vec3 from, Vec3 to, float width, float red, float green, float blue, float alpha0, float alpha1) {
        PowerLooksRender.strip(b, f, new Vec3[]{from, from.lerp(to, 0.5), to}, width, width, 0, red, green, blue, alpha0, alpha1);
    }

    private static Entity other(Minecraft mc, PowerLooks.Shown s) {
        return s.others().isEmpty() || mc.level == null ? null : mc.level.getEntity(s.others().getFirst());
    }

    private static boolean own(Minecraft mc, Entity e) {
        return e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
    }

    /** A clock turned to the viewer: rim, twelve strokes, two hands. */
    private static void clock(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float r, float hour, float minute, float alpha) {
        PathLooksRender.disc(b, f, at, r * 0.97f, r, r * 1.05f, NIGHT_R, NIGHT_G, NIGHT_B, alpha);
        for (int i = 0; i < 12; i++) {
            Vec3 way = PowerLooksRender.flat(f, i * Mth.TWO_PI / 12);
            line(b, f, at.add(way.scale(r * (i % 3 == 0 ? 0.76 : 0.86))), at.add(way.scale(r * 0.93)), r * 0.05f, NIGHT_R, NIGHT_G, NIGHT_B, alpha, alpha);
        }
        line(b, f, at, at.add(PowerLooksRender.flat(f, hour).scale(r * 0.6)), r * 0.10f, 1, 1, 1, alpha, alpha);
        line(b, f, at, at.add(PowerLooksRender.flat(f, minute).scale(r * 0.9)), r * 0.06f, 1, 1, 1, alpha, alpha);
    }

    // ---- Error ------------------------------------------------------------------------------------------------------------------------------------
    /** Drawn with the creatures: they are not quite where they are. */
    static void doubles(Minecraft mc, CastleScenery.Frame f, Entity e, PowerLooks.Shown s, float age, float left, float partial) {
        if (own(mc, e)) return;
        Vec3 at = e.getPosition(partial);
        if (s.kind() == PowerLooks.Kind.SKIPPED) {                                                          // the shadow that took the blow stays behind and goes out
            float t = Mth.clamp(age / 12f, 0, 1);
            Vec3 side = new Vec3(f.right().x, 0, f.right().z).normalize().scale(s.since() % 2 == 0 ? 0.9 : -0.9);
            PaleDoubles.draw(e, f, at.add(side), partial, 0.05f, 0.07f, 0.14f, 0.85f * (1 - t));
            return;
        }
        int step = (int) (age / 3);
        for (int i = 0; i < 2; i++) {
            if (hash(step, 501 + i) < 0.45f) continue;                                                         // it jumps, it does not glide
            Vec3 off = new Vec3((hash(step, 503 + i) - 0.5) * 1.1, 0, (hash(step, 505 + i) - 0.5) * 1.1);
            PaleDoubles.draw(e, f, at.add(off), partial, NIGHT_R, NIGHT_G, NIGHT_B, 0.38f * Math.min(1, left / 10f), 8);
        }
    }

    static void bug(Minecraft mc, CastleScenery.Frame f, Entity e, float age, float left, float partial) {
        float on = smooth(age / 8f) * Math.min(1, left / 12f);
        Vec3 foot = e.getPosition(partial).add(0, 0.05, 0);
        BufferBuilder b = FoolLooksRender.fog();
        for (int i = 0; i < 10; i++) {
            float a = i * 2.4f - age * 0.02f, r = 0.5f + 1.1f * hash(i, 511);
            Vec3 at = foot.add(Mth.cos(a) * r, 0.15, Mth.sin(a) * r);
            PowerLooksRender.curl(b, f, at, 1.5f, a, i, 0.03f, 0.05f, 0.12f, 0.75f * on * PathLooksRender.near(f, at, 0.8f, 2.5f));
        }
        CastleScenery.end(b);
        b = PathLooksRender.light();
        PowerLooksRender.flatRing(b, f, foot, 1.62f * on, 1.70f * on, NIGHT_R, NIGHT_G, NIGHT_B, 0.75f * on);
        int step = (int) (age / 4);                                                                           // a clock on the ground whose hands jump about
        for (int i = 0; i < 12; i++) ray(b, f, foot, i * Mth.TWO_PI / 12, i % 3 == 0 ? 1.28f : 1.42f, 1.56f, 0.06f, 0.8f * on);
        ray(b, f, foot, Mth.TWO_PI * Mth.floor(hash(step, 512) * 12) / 12, 0, 0.85f, 0.09f, 0.9f * on);
        ray(b, f, foot, Mth.TWO_PI * Mth.floor(hash(step, 513) * 12) / 12, 0, 1.3f, 0.06f, 0.9f * on);
        if (!own(mc, e)) for (int i = 0; i < 9; i++) {                                                          // the picture tears in thin lines
            int tick = (int) (age / 2) + i * 7;
            if (hash(tick, 514) < 0.5f) continue;
            double y = hash(tick, 515) * e.getBbHeight() * 1.05;
            Vec3 right = new Vec3(f.right().x, f.right().y, f.right().z), mid = foot.add(0, y, 0).add(right.scale((hash(tick, 516) - 0.5) * 0.9));
            double w = 0.25 + 0.55 * hash(tick, 517);
            line(b, f, mid.subtract(right.scale(w)), mid.add(right.scale(w)), 0.045f, NIGHT_R, NIGHT_G, NIGHT_B, 0.85f * on, 0.85f * on);
        }
        CastleScenery.end(b);
    }

    /** A stroke on the ground. */
    private static void ray(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float turn, float from, float to, float wide, float alpha) {
        Vec3 way = new Vec3(Mth.sin(turn), 0, Mth.cos(turn)), side = new Vec3(way.z, 0, -way.x).scale(wide * 0.5);
        Vec3 p = at.add(way.scale(from)), q = at.add(way.scale(to));
        PowerLooksRender.quad(b, f, p.subtract(side), p.add(side), q.add(side), q.subtract(side), 0.5f, 0.5f, 0.5f, 0.5f, NIGHT_R, NIGHT_G, NIGHT_B, alpha);
    }

    /** The blow arrives somewhere else. */
    static void skipped(Minecraft mc, CastleScenery.Frame f, Entity e, PowerLooks.Shown s, float age, float partial) {
        Entity to = other(mc, s);
        if (to == null) return;
        float t = Mth.clamp(age / 14f, 0, 1);
        Vec3 from = PowerLooksRender.chest(e, partial), end = PowerLooksRender.chest(to, partial), way = end.subtract(from);
        Vec3[] path = new Vec3[7];
        for (int i = 0; i < 7; i++) path[i] = from.add(way.scale(i / 6.0)).add(i == 0 || i == 6 ? Vec3.ZERO : new Vec3((hash(i, 521) - 0.5) * 0.9, (hash(i, 522) - 0.5) * 0.9, (hash(i, 523) - 0.5) * 0.9));
        BufferBuilder b = PathLooksRender.light();
        PowerLooksRender.strip(b, f, path, 0.10f, 0.10f, 0, NIGHT_R, NIGHT_G, NIGHT_B, 0.2f * (1 - t), 0.95f * (1 - t));
        float r = 0.3f + 1.1f * smooth(t);
        PathLooksRender.disc(b, f, end, r * 0.94f, r, r * 1.08f, NIGHT_R, NIGHT_G, NIGHT_B, 0.8f * (1 - t));
        CastleScenery.end(b);
    }

    /** An answer on its way to the wrong one. */
    static void borrowed(Minecraft mc, CastleScenery.Frame f, Entity e, PowerLooks.Shown s, float age, float left, float partial) {
        Entity to = other(mc, s);
        float on = smooth(age / 5f) * Math.min(1, left / 8f);
        Vec3 head = e.getPosition(partial).add(0, e.getBbHeight() * 1.02, 0);
        BufferBuilder b = FoolLooksRender.fog();
        for (int i = 0; i < 6; i++) PowerLooksRender.curl(b, f, head.add(0.3 * Mth.cos(i * 1.05f + age * 0.05f), 0.05 * i - 0.1, 0.3 * Mth.sin(i * 1.05f + age * 0.05f)), 1.0f, i - age * 0.03f, i, 0.03f, 0.05f, 0.12f, 0.75f * on);
        CastleScenery.end(b);
        b = PathLooksRender.light();
        Vec3 above = head.add(0, 2.6, 0);                                                                      // a ray from above that does not reach them
        line(b, f, above, head.add(0, 0.5, 0), 0.5f, 1, 0.95f, 0.80f, 0, 0.45f * on * (1 - smooth((age - 8) / 8f)));
        if (to != null) {
            Vec3 goal = own(mc, to) ? new Vec3(f.x(), f.y() - 0.7, f.z()) : PowerLooksRender.chest(to, partial), from = head.add(0, 0.5, 0);
            for (int i = 0; i < 22; i++) {
                float t = (age - 6 - i * 0.7f) / 13f;
                if (t <= 0 || t >= 1) continue;
                Vec3 at = from.lerp(goal, smooth(t)).add(0, Mth.sin(t * Mth.PI) * 1.3, 0).add(0.12 * Mth.sin(i * 2.1f + age * 0.3f), 0.1 * Mth.cos(i * 1.7f), 0.12 * Mth.cos(i * 2.6f + age * 0.3f));
                PowerLooksRender.glow(b, f, at, 0.16f + 0.10f * hash(i, 531), 1, 0.95f, 0.80f, 0.9f * Math.min(1, (1 - t) * 4) * PathLooksRender.near(f, at, 0.8f, 1.5f));
            }
        }
        CastleScenery.end(b);
    }

    /** A clock behind them runs away, forwards or backwards, and dust of years flies to the thief. */
    static void years(Minecraft mc, CastleScenery.Frame f, Entity e, PowerLooks.Shown s, float age, float left, float partial) {
        float on = smooth(age / 6f) * Math.min(1, left / 12f), r = Math.max(1.1f, e.getBbHeight() * 0.85f) * (0.6f + 0.4f * smooth(age / 8f));
        Vec3 chest = PowerLooksRender.chest(e, partial), eye = new Vec3(f.x(), f.y(), f.z());
        if (!own(mc, e)) {
            Vec3 back = chest.add(chest.subtract(eye).normalize().scale(Math.max(0.6, e.getBbWidth() * 0.8)));
            BufferBuilder b = dark();
            PathLooksRender.disc(b, f, back, 0, r * 0.9f, r, 0.02f, 0.03f, 0.08f, 0.72f * on);
            CastleScenery.end(b);
            b = PathLooksRender.light();
            float run = age * age * 0.012f * s.size();
            clock(b, f, back, r, run / 12 + 0.6f, run, 0.95f * on);
            CastleScenery.end(b);
        }
        Entity to = other(mc, s);
        if (to == null) return;
        Vec3 goal = own(mc, to) ? new Vec3(f.x(), f.y() - 0.7, f.z()) : PowerLooksRender.chest(to, partial);
        BufferBuilder b = PathLooksRender.light();
        for (int i = 0; i < 34; i++) {
            float t = (age - 4 - i * 0.9f) / 18f;
            if (t <= 0 || t >= 1) continue;
            Vec3 from = chest.add((hash(i, 541) - 0.5) * e.getBbWidth(), (hash(i, 542) - 0.5) * e.getBbHeight(), (hash(i, 543) - 0.5) * e.getBbWidth());
            Vec3 at = from.lerp(goal, t * t).add(0, 0.6 * Mth.sin(t * Mth.PI), 0);
            PowerLooksRender.glow(b, f, at, 0.10f + 0.08f * hash(i, 544), NIGHT_R + 0.2f, NIGHT_G + 0.15f, 1, 0.85f * Math.min(1, (1 - t) * 4) * PathLooksRender.near(f, at, 0.8f, 1.5f));
        }
        CastleScenery.end(b);
    }

    // ---- the Black Emperor ----------------------------------------------------------------------------------------------------------------------------
    /** Straight lines of order on the ground that warp, break and go out, and come again. */
    static void entropy(CastleScenery.Frame f, Entity e, PowerLooks.Shown s, float age, float left, float partial) {
        float on = smooth(age / 16f) * smooth(left / 20f), far = s.size() * smooth(age / 26f);
        Vec3 foot = e.getPosition(partial).add(0, 0.07, 0);
        BufferBuilder b = FoolLooksRender.fog();
        for (int i = 0; i < 40; i++) {
            float t = (hash(i, 551) + age * 0.004f) % 1, a = i * 2.39996f + age * 0.004f, r = far * (0.15f + 0.85f * t);
            Vec3 at = foot.add(Mth.cos(a) * r, 0.35 + 0.5 * hash(i, 552), Mth.sin(a) * r);
            PowerLooksRender.curl(b, f, at, 3.6f, a - age * 0.01f, i, 0.02f, 0.03f, 0.07f, 0.5f * on * Mth.sin(t * Mth.PI) * PathLooksRender.near(f, at, 1.2f, 4));
        }
        CastleScenery.end(b);
        for (int pass = 0; pass < 2; pass++) {                                                                        // black strokes with a cold edge
        b = pass == 0 ? dark() : PathLooksRender.light();
        double cell = 2.5, ox = Math.floor(foot.x / cell) * cell, oz = Math.floor(foot.z / cell) * cell;              // the lattice belongs to the world, not to whoever walks
        int n = (int) Math.ceil(far / cell);
        for (int i = -n; i <= n; i++) for (int k = -n; k <= n; k++) for (int d = 0; d < 2; d++) {
            Vec3 p = new Vec3(ox + i * cell, foot.y, oz + k * cell), q = p.add(d == 0 ? cell : 0, 0, d == 0 ? 0 : cell);
            double away = p.lerp(q, 0.5).distanceTo(foot);
            if (away > far) continue;
            int id = Mth.floor(p.x / cell) * 31 + Mth.floor(p.z / cell) * 17 + d * 7;
            float life = (age * 0.013f + hash(id, 553)) % 1, bend = life * life * 1.5f;                                 // each is born straight
            Vec3 p2 = p.add((hash(id, 554) - 0.5) * bend, bend * 0.5 * hash(id, 555), (hash(id, 556) - 0.5) * bend), q2 = q.add((hash(id, 557) - 0.5) * bend, bend * 0.5 * hash(id, 558), (hash(id, 559) - 0.5) * bend);
            float glow = on * Mth.sin(life * Mth.PI) * (float) (1 - 0.75 * away / Math.max(1, far)) * 0.75f;
            if (glow <= 0.03f) continue;
            if (pass == 0) line(b, f, p2, q2, 0.22f, 0.01f, 0.012f, 0.03f, Math.min(1, glow * 1.5f), Math.min(1, glow * 1.5f) * (1 - life));
            else line(b, f, p2, q2, 0.06f, COLD_R, COLD_G, COLD_B, glow, glow * (1 - life));
        }
        CastleScenery.end(b);
        }
    }

    /** Black pillars stand round the place, and over its middle hangs a black crown. */
    static void law(Minecraft mc, CastleScenery.Frame f, PowerLooks.Shown s, float age, float left) {
        float on = smooth(left / 20f), r = s.size();
        float[] g = PowerLooksRender.ground(mc.level, s, r);
        int n = 16;
        for (int pass = 0; pass < 2; pass++) {
            BufferBuilder b = pass == 0 ? dark() : PathLooksRender.light();
            for (int i = 0; i < n; i++) {
                float up = smooth((age - 2 - i * 0.6f) / 9f) * on, a = i * Mth.TWO_PI / n;
                if (up < 0.01f) continue;
                double x = Mth.cos(a) * r, z = Mth.sin(a) * r, y = PowerLooksRender.high(g, x / r * 0.5 + 0.5, z / r * 0.5 + 0.5) - 0.5, h = (i % 4 == 0 ? 20 : 12) * up;
                Vec3 foot = s.at().add(x, y, z), top = foot.add(0, h, 0);
                if (pass == 0) pillar(b, f, foot, top, 0.8f, 0.01f, 0.012f, 0.03f, 0.96f);
                else {
                    Vec3 side = across(f, foot).scale(0.44);
                    line(b, f, foot.add(side), top.add(side), 0.20f, COLD_R, COLD_G, COLD_B, 0.9f * up, 0.5f * up);
                    line(b, f, foot.subtract(side), top.subtract(side), 0.20f, COLD_R, COLD_G, COLD_B, 0.9f * up, 0.5f * up);
                }
            }
            crown(b, f, s.at().add(0, 17 - 6 * (1 - smooth(age / 22f)), 0), 5.5f * smooth((age - 4) / 16f) * on, 3.4f * smooth((age - 8) / 14f) * on, age * 0.004f, 12, pass == 1, on);
            if (pass == 1) {
                float beat = Math.min(1, age / 18f);                                                                   // the word goes out once
                if (beat < 1) PowerLooksRender.flatRing(b, f, s.at().add(0, 0.12, 0), r * beat * 0.97f, r * beat + 0.2f, COLD_R, COLD_G, COLD_B, 0.9f * (1 - beat * 0.5f));
            }
            CastleScenery.end(b);
        }
    }

    private static Vec3 across(CastleScenery.Frame f, Vec3 at) {
        Vec3 to = new Vec3(f.x() - at.x, 0, f.z() - at.z);
        return to.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : new Vec3(-to.z, 0, to.x).normalize();
    }

    /** Sharp edges: the middle of the puff is solid. */
    private static void pillar(BufferBuilder b, CastleScenery.Frame f, Vec3 foot, Vec3 top, float wide, float red, float green, float blue, float alpha) {
        Vec3 side = across(f, foot).scale(wide * 0.5);
        PowerLooksRender.quad(b, f, foot.subtract(side), foot.add(side), top.add(side), top.subtract(side), 0.5f, 0.5f, 0.5f, 0.5f, red, green, blue, alpha);
    }

    /** A band with points, standing in the air. */
    private static void crown(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float r, float h, float turn, int points, boolean edge, float alpha) {
        if (r < 0.05f) return;
        int n = points * 2;
        for (int i = 0; i < n; i++) {
            float a = turn + i * Mth.TWO_PI / n, c = turn + (i + 1) * Mth.TWO_PI / n;
            Vec3 p = at.add(Mth.cos(a) * r, 0, Mth.sin(a) * r), q = at.add(Mth.cos(c) * r, 0, Mth.sin(c) * r);
            Vec3 p2 = p.add(0, h * (i % 2 == 0 ? (i % 4 == 0 ? 1 : 0.72) : 0.32), 0), q2 = q.add(0, h * ((i + 1) % 2 == 0 ? ((i + 1) % 4 == 0 ? 1 : 0.72) : 0.32), 0);
            if (edge) {
                line(b, f, p2, q2, r * 0.028f, COLD_R, COLD_G, COLD_B, 0.95f * alpha, 0.95f * alpha);
                line(b, f, p, q, r * 0.02f, COLD_R, COLD_G, COLD_B, 0.7f * alpha, 0.7f * alpha);
            } else PowerLooksRender.quad(b, f, p, q, q2, p2, 0.5f, 0.5f, 0.5f, 0.5f, 0.01f, 0.012f, 0.03f, 0.92f * alpha);
        }
    }

    /** Everything is drawn in, stands still, and then the Emperor is there again. */
    static void returns(Minecraft mc, CastleScenery.Frame f, Entity e, float age, float left, float partial) {
        Vec3 foot = e.getPosition(partial).add(0, 0.06, 0), head = foot.add(0, e.getBbHeight() + 0.12, 0);
        float in = 1 - smooth(age / 12f), out = smooth((age - 12) / 16f), on = Math.min(1, left / 14f);
        BufferBuilder b = FoolLooksRender.fog();
        for (int i = 0; i < 26; i++) {
            float a = i * 2.39996f, r = 0.8f + 6 * in * hash(i, 561) + 7 * out;
            Vec3 at = foot.add(Mth.cos(a) * r, 0.4 + 1.2 * hash(i, 562), Mth.sin(a) * r);
            PowerLooksRender.curl(b, f, at, 2.2f + 1.5f * out, a + age * 0.02f, i, 0.015f, 0.02f, 0.06f, 0.8f * (1 - out) * PathLooksRender.near(f, at, 0.8f, 3));
        }
        CastleScenery.end(b);
        boolean self = own(mc, e);
        for (int pass = 0; pass < 2; pass++) {
            b = pass == 0 ? dark() : PathLooksRender.light();
            float column = smooth((age - 10) / 5f) * (1 - smooth((age - 20) / 22f));
            if (column > 0.01f && !self) {
                if (pass == 0) pillar(b, f, foot, foot.add(0, 26, 0), 1.7f * column, 0.01f, 0.012f, 0.03f, 0.9f * column);
                else for (int k = -1; k < 2; k += 2) line(b, f, foot.add(across(f, foot).scale(k * 0.85 * column)), foot.add(across(f, foot).scale(k * 0.85 * column)).add(0, 26, 0), 0.12f, COLD_R, COLD_G, COLD_B, column, 0.2f * column);
            }
            if (!self) crown(b, f, head, 0.42f * smooth((age - 14) / 10f), 0.34f, age * 0.01f, 6, pass == 1, on);
            if (pass == 1 && out > 0 && out < 1) PowerLooksRender.flatRing(b, f, foot, 9 * out * 0.95f, 9 * out + 0.1f, COLD_R, COLD_G, COLD_B, 0.95f * (1 - out));
            CastleScenery.end(b);
        }
    }

    // ---- the Red Priest ------------------------------------------------------------------------------------------------------------------------------------
    /** Rage smokes from their heads; or (size 1) a red thread tells them who it was. */
    static void incited(Minecraft mc, CastleScenery.Frame f, Entity e, PowerLooks.Shown s, float age, float left, float partial) {
        if (own(mc, e)) return;
        float on = smooth(age / 8f) * Math.min(1, left / 12f), wide = Math.max(0.5f, e.getBbWidth());
        Vec3 head = e.getPosition(partial).add(0, e.getBbHeight() * 0.92, 0);
        if (s.size() < 1) {
            BufferBuilder b = FoolLooksRender.fog();
            for (int i = 0; i < (PowerLooksRender.crowd ? 4 : 8); i++) {
                float t = (age * 0.022f + i / 8f) % 1;
                Vec3 at = head.add(wide * 0.35 * Mth.sin(i * 2.3f + age * 0.05f) * (1 + t), t * 1.1, wide * 0.35 * Mth.cos(i * 1.9f + age * 0.04f) * (1 + t));
                PowerLooksRender.curl(b, f, at, wide * (0.8f + 0.9f * t), i + age * 0.03f, i, i % 2 == 0 ? 0.42f : 0.04f, 0.01f, 0.01f, 0.75f * on * Mth.sin(t * Mth.PI));
            }
            CastleScenery.end(b);
            b = PathLooksRender.light();
            for (int i = 0; i < 9; i++) {
                float t = (age * 0.03f + hash(i, 571)) % 1;
                PowerLooksRender.glow(b, f, head.add((hash(i, 572) - 0.5) * wide * 1.4, t * 1.5 - 0.3, (hash(i, 573) - 0.5) * wide * 1.4), 0.09f, 1, EMBER_G * (1 - t), EMBER_B, on * (1 - t));
            }
            CastleScenery.end(b);
            return;
        }
        Entity to = other(mc, s);
        if (to == null) return;
        Vec3 end = to.getPosition(partial).add(0, to.getBbHeight() * 0.92, 0);
        float runs = smooth(age / 12f);
        Vec3[] path = new Vec3[9];
        for (int i = 0; i < 9; i++) {
            float t = i / 8f * runs;
            path[i] = head.lerp(end, t).add(0, 0.7 * Mth.sin(t * Mth.PI) + 0.05 * Mth.sin(age * 0.3f + i), 0);
        }
        BufferBuilder b = dark();
        PowerLooksRender.strip(b, f, path, 0.13f, 0.13f, 0, 0.62f, 0.02f, 0.02f, on, on);
        CastleScenery.end(b);
        b = PathLooksRender.light();
        PowerLooksRender.glow(b, f, path[8], 0.5f, BLOOD_R, BLOOD_G, BLOOD_B, 0.7f * on);
        CastleScenery.end(b);
    }

    /** A spear of fire out of the sky, and black smoke that rolls away from it. Small (size below 5): only a flame that goes out. */
    static void descend(CastleScenery.Frame f, PowerLooks.Shown s, float age, float left) {
        Vec3 at = s.at();
        boolean great = s.size() >= 5;
        float t = Mth.clamp(age / 24f, 0, 1), gone = Math.min(1, left / 14f), big = s.size();
        BufferBuilder b = FoolLooksRender.fog();
        int n = great ? 34 : 10;
        for (int i = 0; i < n; i++) {
            float a = i * 2.39996f, r = big * smooth(t) * (0.45f + 0.55f * hash(i, 581));
            Vec3 p = at.add(Mth.cos(a) * r, 0.5 + 1.6 * hash(i, 582) * t, Mth.sin(a) * r);
            boolean red = i % 4 == 0;
            PowerLooksRender.curl(b, f, p, (great ? 2.8f : 1.2f) * (0.6f + t), a + age * 0.03f, i, red ? 0.42f : 0.03f, red ? 0.03f : 0.015f, 0.015f, 0.85f * gone * PathLooksRender.near(f, p, 0.8f, 3));
        }
        CastleScenery.end(b);
        float beam = (1 - smooth((age - 5) / 12f)) * Math.min(1, age + 0.3f);
        if (beam > 0.01f) {                                                                                              // a red one behind the bright one: by day the sky would wash it out
            b = dark();
            line(b, f, at, at.add(0, great ? 34 : 3, 0), (great ? 3.4f : 1.1f) * beam, 0.62f, 0.02f, 0.02f, beam, 0.3f * beam);
            CastleScenery.end(b);
        }
        b = PathLooksRender.light();
        if (beam > 0.01f) {
            double h = great ? 34 : 3;
            line(b, f, at, at.add(0, h, 0), (great ? 2.6f : 0.8f) * beam, BLOOD_R, BLOOD_G, BLOOD_B, 0.9f * beam, 0);
            line(b, f, at, at.add(0, h, 0), (great ? 0.9f : 0.3f) * beam, 1, 0.75f, 0.45f, beam, 0);
        }
        if (t < 1) PowerLooksRender.flatRing(b, f, at.add(0, 0.1, 0), big * smooth(t) * 0.90f, big * smooth(t) + 0.12f, 1, EMBER_G, EMBER_B, 0.95f * (1 - t));
        for (int i = 0; i < (great ? 60 : 14); i++) {                                                                    // embers fly and fall
            float a = hash(i, 583) * Mth.TWO_PI, v = 0.10f + 0.22f * hash(i, 584), k = age;
            double y = 0.2 + (0.18 + 0.22 * hash(i, 585)) * k - 0.011 * k * k;
            if (y < 0.03) continue;
            PowerLooksRender.glow(b, f, at.add(Mth.cos(a) * v * k, y, Mth.sin(a) * v * k), 0.12f + 0.08f * hash(i, 586), 1, EMBER_G, EMBER_B, gone);
        }
        CastleScenery.end(b);
    }
}
