package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.link.FoolFates;
import com.mcslop.tensuralotm.link.PowerLooks;
import com.mcslop.tensuralotm.skill.SkillFx;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** The looks of the Fool's Sequence 2 and 1, called from {@link PowerLooksRender}; and what they keep from eyes and ears. */
public final class FoolLooksRender {
    private FoolLooksRender() {}

    private static final ResourceLocation PILLAR = block("quartz_pillar"), STONE = block("polished_andesite"), MARBLE = block("quartz_block_side"), CLOTH = block("red_wool"),
            WOOD = block("dark_oak_planks"), GOLD = block("gold_block");
    /** Old pictures fade to this. */
    private static final float RED = 0.93f, GREEN = 0.87f, BLUE = 0.76f;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private static ResourceLocation block(String name) {
        return ResourceLocation.withDefaultNamespace("textures/block/" + name + ".png");
    }

    // ---- what nobody outside the curtain sees or hears ------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onSound(PlaySoundEvent event) {
        SoundInstance s = event.getSound();
        Minecraft mc = Minecraft.getInstance();
        if (s == null || PowerLooks.CLIENT.isEmpty() || mc.player == null || s.isRelative() || s.getAttenuation() == SoundInstance.Attenuation.NONE) return;
        if (PowerLooks.behindCurtain(new Vec3(s.getX(), s.getY(), s.getZ()), mc.player)) event.setSound(null);
    }

    /** Only whoever laid the threads can tell. */
    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (event.getEntity() != null && event.getEntity().getUUID().equals(FoolFates.threadsOf(event.getItemStack())))
            event.getToolTip().add(Component.translatable("tensuralotm.fool.threads.in_it").withColor(SkillFx.color("fool")));
    }

    // ---- a scene from history: the hall ----------------------------------------------------------------------------------------------------
    /** A block of stone or wood whose texture keeps its size. */
    private static void solid(BufferBuilder b, CastleScenery.Frame f, Vec3 o, PowerLooksRender.Axes a, double x0, double x1, double y0, double y1, double z0, double z1, float light) {
        Vec3[] p = new Vec3[8];
        for (int i = 0; i < 8; i++) p[i] = a.at(o, (i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1);
        float w = (float) (x1 - x0), h = (float) (y1 - y0), d = (float) (z1 - z0);
        face(b, f, p[0], p[1], p[3], p[2], w, h, 0.84f * light);
        face(b, f, p[5], p[4], p[6], p[7], w, h, 0.84f * light);
        face(b, f, p[4], p[0], p[2], p[6], d, h, 0.66f * light);
        face(b, f, p[1], p[5], p[7], p[3], d, h, 0.66f * light);
        face(b, f, p[2], p[3], p[7], p[6], w, d, light);
        face(b, f, p[4], p[5], p[1], p[0], w, d, 0.5f * light);
    }

    private static void face(BufferBuilder b, CastleScenery.Frame f, Vec3 p, Vec3 q, Vec3 r, Vec3 s, float w, float h, float light) {
        PowerLooksRender.quad(b, f, p, q, r, s, 0, 0, w, h, RED * light, GREEN * light, BLUE * light, 1);
    }

    private static PowerLooksRender.Axes facing(double turn) {
        Vec3 out = new Vec3(Math.cos(turn), 0, Math.sin(turn));
        return new PowerLooksRender.Axes(new Vec3(-out.z, 0, out.x), UP, out);
    }

    private static final int COLUMNS = 14;
    private static final double HIGH = 8.4;

    static void hall(CastleScenery.Frame f, PowerLooks.Shown s, float age, float left) {
        float down = PowerLooksRender.smooth(left / 18f), floor = PowerLooksRender.smooth(age / 16f) * down;
        double r = s.size() - 0.9, step = Math.PI * 2 / COLUMNS;
        Vec3 o = s.at().add(0, -0.35 + 0.4 * floor, 0);
        RenderSystem.defaultBlendFunc();
        // the floor, in squares of its own
        RenderSystem.setShaderTexture(0, STONE);
        BufferBuilder b = CastleScenery.begin();
        int n = 56;
        double[] rings = {0, 4, 8, 12, s.size()};
        for (int i = 0; i < n; i++) {
            double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
            for (int k = 0; k < rings.length - 1; k++) {
                float light = k % 2 == 0 ? 0.95f : 0.82f, alpha = floor * (k == 3 ? 0.9f : 1);
                for (int c = 0; c < 4; c++) {
                    double rad = c < 2 ? rings[k] : rings[k + 1], a = c == 0 || c == 3 ? a0 : a1, x = Math.cos(a) * rad, z = Math.sin(a) * rad;
                    PowerLooksRender.vertex(b, f, o.add(x, 0, z), (float) x, (float) z, RED * light, GREEN * light, BLUE * light, alpha);
                }
            }
        }
        CastleScenery.end(b);
        // columns come up one after another, and the beams across them last
        RenderSystem.setShaderTexture(0, PILLAR);
        b = CastleScenery.begin();
        for (int i = 0; i < COLUMNS; i++) {
            double sink = sink(i, age, down);
            Vec3 foot = o.add(Math.cos(i * step) * r, sink, Math.sin(i * step) * r);
            int sides = 10;
            for (int k = 0; k < sides; k++) {
                double a0 = k * Math.PI * 2 / sides, a1 = (k + 1) * Math.PI * 2 / sides;
                float light = 0.68f + 0.26f * (float) Math.max(0, Math.cos(a0 - 0.8));
                Vec3 x = new Vec3(Math.cos(a0), 0, Math.sin(a0)), z = new Vec3(Math.cos(a1), 0, Math.sin(a1));
                PowerLooksRender.quad(b, f, foot.add(x.scale(0.56)).add(0, 0.5, 0), foot.add(z.scale(0.56)).add(0, 0.5, 0), foot.add(z.scale(0.46)).add(0, HIGH - 0.6, 0),
                        foot.add(x.scale(0.46)).add(0, HIGH - 0.6, 0), k / 5f, 0, (k + 1) / 5f, (float) HIGH - 1.1f, RED * light, GREEN * light, BLUE * light, 1);
            }
        }
        CastleScenery.end(b);
        RenderSystem.setShaderTexture(0, MARBLE);
        b = CastleScenery.begin();
        double beams = (1 - PowerLooksRender.smooth((age - 26) / 16f)) * 7 + (1 - down) * -(HIGH + 3);
        for (int i = 0; i < COLUMNS; i++) {
            Vec3 foot = o.add(Math.cos(i * step) * r, sink(i, age, down), Math.sin(i * step) * r);
            PowerLooksRender.Axes a = facing(i * step), mid = facing((i + 0.5) * step);
            solid(b, f, foot, a, -0.8, 0.8, 0, 0.5, -0.8, 0.8, 0.95f);
            solid(b, f, foot, a, -0.75, 0.75, HIGH - 0.6, HIGH, -0.75, 0.75, 1);
            if (age < 20) continue;
            double reach = Math.sin(step / 2) * r + 0.12, flat = Math.cos(step / 2) * r;
            Vec3 beam = o.add(Math.cos((i + 0.5) * step) * flat, HIGH + beams, Math.sin((i + 0.5) * step) * flat);
            solid(b, f, beam, mid, -reach, reach, 0, 0.8, -0.55, 0.55, 0.96f);
            solid(b, f, beam, mid, -reach - 0.08, reach + 0.08, 0.8, 1.15, -0.8, 0.8, 1);
        }
        PowerLooksRender.Axes front = facing(Math.PI / 2);                                // the far end, where the consuls sat
        Vec3 dais = o.add(0, -1.4 * (1 - PowerLooksRender.smooth((age - 14) / 14f)) - 1.6 * (1 - down), 0);
        for (int k = 0; k < 3; k++) solid(b, f, dais, front, -5.5 + k * 0.7, 5.5 - k * 0.7, 0, 0.28 * (k + 1), 6.4 + k * 0.7, 11.4, 0.9f + 0.05f * k);
        CastleScenery.end(b);
        RenderSystem.setShaderTexture(0, WOOD);
        b = CastleScenery.begin();
        for (int k = -1; k <= 1; k++) {
            double x = k * 2.6, up = 0.84, tall = k == 0 ? 3.4 : 2.9;
            solid(b, f, dais, front, x - 0.75, x + 0.75, up, up + 0.75, 9.2, 10.5, 0.8f);
            solid(b, f, dais, front, x - 0.75, x + 0.75, up + 0.75, up + tall, 10.2, 10.5, 0.8f);
            solid(b, f, dais, front, x - 0.75, x - 0.5, up + 0.75, up + 1.3, 9.2, 10.2, 0.75f);
            solid(b, f, dais, front, x + 0.5, x + 0.75, up + 0.75, up + 1.3, 9.2, 10.2, 0.75f);
        }
        CastleScenery.end(b);
        RenderSystem.setShaderTexture(0, GOLD);
        b = CastleScenery.begin();
        for (int k = -1; k <= 1; k++) {
            double x = k * 2.6, top = 0.84 + (k == 0 ? 3.4 : 2.9);
            solid(b, f, dais, front, x - 0.85, x + 0.85, top, top + 0.18, 10.12, 10.58, 0.95f);
            solid(b, f, dais, front, x - 0.2, x + 0.2, top + 0.18, top + 0.5, 10.25, 10.45, 1);
        }
        CastleScenery.end(b);
        // the carpet, the seats and the banners
        RenderSystem.setShaderTexture(0, CLOTH);
        b = CastleScenery.begin();
        solid(b, f, o, front, -1.2, 1.2, -0.02, 0.035, -s.size() + 1.6, 6.4, 0.85f * Math.max(0.2f, floor));
        for (int k = -1; k <= 1; k++) solid(b, f, dais, front, k * 2.6 - 0.48, k * 2.6 + 0.48, 1.59, 1.7, 9.25, 10.2, 0.9f);
        float fall = PowerLooksRender.smooth((age - 40) / 14f);
        if (fall > 0) for (int i = 0; i < COLUMNS; i += 2) {
            double at = (i + 0.5) * step, far = Math.cos(step / 2) * r - 0.6;
            PowerLooksRender.Axes a = facing(at);
            Vec3 hang = o.add(Math.cos(at) * far, HIGH + beams, Math.sin(at) * far);
            int parts = 8;
            for (int k = 0; k < parts; k++) {
                double y0 = -k * 0.55 * fall, y1 = -(k + 1) * 0.55 * fall, sway0 = Math.sin(age * 0.05 + i + k * 0.6) * 0.035 * k, sway1 = Math.sin(age * 0.05 + i + (k + 1) * 0.6) * 0.035 * (k + 1);
                double w1 = k == parts - 1 ? 0.35 : 0.9;
                float light = 0.8f + 0.1f * (float) Math.sin(age * 0.05 + i + k * 0.6);
                PowerLooksRender.quad(b, f, a.at(hang, -w1, y1, sway1), a.at(hang, w1, y1, sway1), a.at(hang, 0.9, y0, sway0), a.at(hang, -0.9, y0, sway0), 0, k * 0.55f, 1.8f, (k + 1) * 0.55f,
                        RED * light, GREEN * light, BLUE * light, 1);
            }
        }
        CastleScenery.end(b);
    }

    private static double sink(int i, float age, float down) {
        return -(1 - PowerLooksRender.smooth((age - 4 - (i % 7) * 2.2f) / 18f)) * (HIGH + 1.5) - (1 - down) * (HIGH + 1.5);
    }

    /** Gray fog of history round the hall, and dust in its light. */
    static void hallLight(CastleScenery.Frame f, PowerLooks.Shown s, float age, float left) {
        float k = PowerLooksRender.smooth(age / 24f) * PowerLooksRender.smooth(left / 18f);
        float thick = Math.max(0, 1 - age / 60f);                                               // it comes out of the fog of history
        BufferBuilder b = fog();
        for (int i = 0; i < 44; i++) {
            float a = i * Mth.TWO_PI / 44 + age * 0.0018f * (i % 2 == 0 ? 1 : -1), r = s.size() * (1.0f + 0.12f * PowerLooksRender.hash(i, 141));
            curl(b, f, s.at().add(Mth.cos(a) * r, 0.6 + 3.6 * PowerLooksRender.hash(i, 142), Mth.sin(a) * r), 5.5f, PowerLooksRender.hash(i, 143) * 6 + age * 0.002f, i, 0.42f * k);
        }
        for (int i = 0; i < 40; i++) {
            float a = i * 2.4f + age * 0.003f, r = s.size() * Mth.sqrt((i + 0.5f) / 40);
            curl(b, f, s.at().add(Mth.cos(a) * r, 0.35 + thick * 2.6 * PowerLooksRender.hash(i, 147), Mth.sin(a) * r), 3.4f + 2.6f * thick, a, i, (0.10f + 0.6f * thick) * k);
        }
        CastleScenery.end(b);
        PowerLooksRender.glowing();
        b = CastleScenery.begin();
        for (int i = 0; i < 46; i++) {
            float a = PowerLooksRender.hash(i, 144) * Mth.TWO_PI + age * 0.002f, r = s.size() * 0.85f * Mth.sqrt(PowerLooksRender.hash(i, 145));
            double y = (PowerLooksRender.hash(i, 146) * 7 + age * 0.006) % 7;
            PowerLooksRender.glow(b, f, s.at().add(Mth.cos(a) * r, 0.3 + y, Mth.sin(a) * r), 0.07f, 1f, 0.9f, 0.65f, (0.35f + 0.3f * Mth.sin(age * 0.07f + i)) * k);
        }
        CastleScenery.end(b);
    }

    // ---- the Realm of Mysteries: a curtain ---------------------------------------------------------------------------------------------------
    /** From outside it is as solid as a wall and drawn with the solid things. */
    static void realm(Minecraft mc, CastleScenery.Frame f, PowerLooks.Shown s, float age, float left, boolean solid) {
        Vec3 eye = new Vec3(f.x(), f.y(), f.z());
        boolean mine = mc.getCameraEntity() != null && s.others().contains(mc.getCameraEntity().getId());
        boolean inside = eye.subtract(s.at()).horizontalDistance() < s.size();
        float k = PowerLooksRender.smooth(age / 26f) * PowerLooksRender.smooth(left / 16f), thick = mine ? 0.5f : 0.92f;
        if (solid || !inside && !mine) return;                                                    // from outside there is nothing: no one would walk into it
        if (!inside) {                                                                           // those it belongs to see where it stands
            RenderSystem.setShaderTexture(0, PowerLooksRender.PUFF);
            PowerLooksRender.glowing();
            BufferBuilder ring = CastleScenery.begin();
            PowerLooksRender.flatRing(ring, f, s.at().add(0, 0.1, 0), (float) s.size() - 0.5f, (float) s.size() + 0.4f, 0.55f, 0.35f, 0.95f, 0.3f * k);
            CastleScenery.end(ring);
            return;
        }
        double top = 13, foot = top - (top + 9) * k;
        int n = 120, rows = 7;
        RenderSystem.setShaderTexture(0, PowerLooksRender.PUFF);
        RenderSystem.defaultBlendFunc();
        BufferBuilder b = CastleScenery.begin();
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < rows; j++) {
                for (int c = 0; c < 4; c++) {
                    int at = c == 0 || c == 3 ? i : i + 1;
                    double t = (j + (c < 2 ? 0 : 1)) / (double) rows;                         // 0 at the top
                    float a = at * Mth.TWO_PI / n, fold = Mth.sin(a * 30 + 0.5f * Mth.sin(age * 0.02f + a * 3)), drift = Mth.sin(a * 7 - age * 0.018f + (float) t * 3);
                    double r = s.size() + fold * 0.28 * (0.4 + t) + drift * 0.18 * t;
                    float light = 0.62f + 0.26f * fold + 0.12f * drift, hem = t > 0.96 ? 1.5f : 1;
                    PowerLooksRender.vertex(b, f, s.at().add(Mth.cos(a) * r, Mth.lerp(t, top, foot), Mth.sin(a) * r), 0.5f, 0.5f, 0.40f * light * hem, 0.30f * light * hem, 0.60f * light * hem, thick);
                }
            }
            for (int j = 0; j < 4; j++) {                                                      // drawn together over the middle
                for (int c = 0; c < 4; c++) {
                    float a = (c == 0 || c == 3 ? i : i + 1) * Mth.TWO_PI / n, t = (j + (c < 2 ? 0 : 1)) / 4f, fold = Mth.sin(a * 30) * (1 - t);
                    double r = s.size() * Mth.cos(t * Mth.HALF_PI) + fold * 0.11;
                    float light = 0.60f + 0.26f * fold - 0.25f * t;
                    PowerLooksRender.vertex(b, f, s.at().add(Mth.cos(a) * r, top + 5 * Mth.sin(t * Mth.HALF_PI), Mth.sin(a) * r), 0.5f, 0.5f, 0.40f * light, 0.30f * light, 0.60f * light, thick * Math.min(1, k * 2));
                }
            }
        }
        CastleScenery.end(b);
        RenderSystem.depthMask(false);
        PowerLooksRender.glowing();
        b = CastleScenery.begin();
        PowerLooksRender.flatRing(b, f, s.at().add(0, 0.1, 0), (float) s.size() - 0.8f, (float) s.size() + 0.5f, 0.55f, 0.35f, 0.95f, 0.35f * k);
        if (inside) for (int i = 0; i < 60; i++) {                                             // stars on the inside of it
            float a = PowerLooksRender.hash(i, 151) * Mth.TWO_PI + age * 0.0006f, r = s.size() * 0.95f;
            PowerLooksRender.glow(b, f, s.at().add(Mth.cos(a) * r, 2 + 12 * PowerLooksRender.hash(i, 152), Mth.sin(a) * r), 0.22f, 0.8f, 0.75f, 1f, (0.3f + 0.4f * Mth.sin(age * 0.05f + i * 2)) * k);
        }
        CastleScenery.end(b);
        RenderSystem.depthMask(solid);
    }

    // ---- the endless path: only the one who laid it sees this, over the heads of those who walk it ------------------------------------------------
    static void path(CastleScenery.Frame f, Entity e, float age, float left, float partial) {
        if (e == null) return;
        float k = PowerLooksRender.smooth(age / 10f) * Math.min(1, left / 10f), size = Mth.clamp(e.getBbWidth() * 0.9f, 0.5f, 2f);
        Vec3 at = e.getPosition(partial).add(0, e.getBbHeight() + 0.75 + size * 0.4, 0);
        RenderSystem.setShaderTexture(0, PowerLooksRender.PUFF);
        RenderSystem.defaultBlendFunc();
        Vec3[] loop = new Vec3[41], runs = new Vec3[12];
        for (int i = 0; i < loop.length; i++) loop[i] = eight(f, at, size, i * Mth.TWO_PI / 40);
        for (int i = 0; i < runs.length; i++) runs[i] = eight(f, at, size, age * 0.11f - i * 0.09f);
        BufferBuilder b = CastleScenery.begin();
        PowerLooksRender.strip(b, f, loop, 0.22f, 0.22f, 0, 0.02f, 0.02f, 0.03f, 0.8f * k, 0.8f * k);
        CastleScenery.end(b);
        PowerLooksRender.glowing();
        b = CastleScenery.begin();
        PowerLooksRender.strip(b, f, loop, 0.06f, 0.06f, 0, 0.72f, 0.76f, 0.84f, 0.8f * k, 0.8f * k);
        PowerLooksRender.strip(b, f, runs, 0.14f, 0.04f, 0, 1f, 1f, 1f, k, 0);
        CastleScenery.end(b);
    }

    /** A figure of eight that lies on its side. */
    private static Vec3 eight(CastleScenery.Frame f, Vec3 at, float size, float t) {
        float d = 1 + Mth.sin(t) * Mth.sin(t), x = size * Mth.cos(t) / d, y = size * Mth.sin(t) * Mth.cos(t) / d;
        return at.add(PowerLooksRender.flat(f, 0).scale(x)).add(PowerLooksRender.flat(f, Mth.HALF_PI).scale(y));
    }

    // ---- what all of it is made of: gray-white fog, black threads, and pale selves -------------------------------------------------------------
    private static final float FOG_RED = 0.80f, FOG_GREEN = 0.83f, FOG_BLUE = 0.88f;

    /** Fog is no lamp: it is as bright as where the viewer stands. */
    private static float lit = 1;

    static BufferBuilder fog() {
        Minecraft mc = Minecraft.getInstance();
        var here = net.minecraft.core.BlockPos.containing(mc.gameRenderer.getMainCamera().getPosition());
        float sky = mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, here) / 15f * mc.level.getSkyDarken(1), lamp = mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, here) / 15f;
        lit = 0.42f + 0.58f * Math.max(sky, lamp);
        RenderSystem.setShaderTexture(0, PowerLooksRender.MIST);
        RenderSystem.defaultBlendFunc();
        return CastleScenery.begin();
    }

    static void curl(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float size, float roll, int which, float alpha) {
        PowerLooksRender.curl(b, f, at, size, roll, which, FOG_RED * lit, FOG_GREEN * lit, FOG_BLUE * (0.1f + 0.9f * lit), alpha);
    }

    /** A thread as fine as a hair: black, with a glint of silver that runs along it. */
    private static void thread(CastleScenery.Frame f, java.util.List<Vec3[]> paths, float age, float start, float end) {
        thread(f, paths, age, start, end, 1);
    }

    /** {@code first}: how thick it begins, of its whole width; thin where it begins right before the eye. */
    private static void thread(CastleScenery.Frame f, java.util.List<Vec3[]> paths, float age, float start, float end, float first) {
        RenderSystem.setShaderTexture(0, PowerLooksRender.PUFF);
        RenderSystem.defaultBlendFunc();
        BufferBuilder b = CastleScenery.begin();
        for (Vec3[] path : paths) for (int i = 0; i < 2; i++) PowerLooksRender.strip(b, f, path, 0.06f * first, 0.06f, 0, 0.01f, 0.01f, 0.02f, start, end);
        CastleScenery.end(b);
        PowerLooksRender.glowing();
        b = CastleScenery.begin();
        for (int i = 0; i < paths.size(); i++) {
            Vec3[] path = paths.get(i);
            PowerLooksRender.strip(b, f, path, 0.018f * first, 0.018f, 0, 0.72f, 0.76f, 0.84f, 0.55f * start, 0.55f * end);
            int n = path.length - 1, from = (int) (Mth.frac(age * 0.035f + PowerLooksRender.hash(i, 171)) * (n + 5)) - 4;
            if (from < 0 || from + 2 > n) continue;
            float there = Mth.lerp(from / (float) n, start, end);
            PowerLooksRender.strip(b, f, java.util.Arrays.copyOfRange(path, from, Math.min(n, from + 4) + 1), 0.045f * Math.max(first, from / (float) n), 0.02f, 0, 0.95f, 0.97f, 1f, 0, there);
        }
        CastleScenery.end(b);
    }

    private static Vec3 sideways(Entity e, float partial) {
        float yaw = (e instanceof net.minecraft.world.entity.LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : e.getYRot()) * Mth.DEG_TO_RAD;
        return new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
    }

    /** Head, shoulders, hands and knees: where strings are tied. */
    private static Vec3 tied(Entity e, int i, float partial) {
        double w = e.getBbWidth(), h = e.getBbHeight();
        double[][] spots = {{0, 1}, {-0.62, 0.48}, {0.62, 0.48}, {-0.4, 0.76}, {0.4, 0.76}, {-0.22, 0.3}, {0.22, 0.3}};
        return e.getPosition(partial).add(sideways(e, partial).scale(spots[i][0] * w)).add(0, spots[i][1] * h, 0);
    }

    // ---- Fooling: somebody else pulls the strings ----------------------------------------------------------------------------------------------
    static void fooled(CastleScenery.Frame f, Entity e, float age, float left, float partial) {
        float k = PowerLooksRender.smooth(age / 10f) * Math.min(1, left / 12f), w = Math.max(0.6f, e.getBbWidth());
        java.util.List<Vec3[]> strings = new java.util.ArrayList<>();
        for (int i = 0; i < (PowerLooksRender.crowd ? 3 : 7); i++) {
            Vec3 low = tied(e, i, partial);
            float tall = (5.5f + 2.5f * PowerLooksRender.hash(i, 172)) * (0.6f + 0.4f * w), jerk = Math.max(0, Mth.sin(age * 0.11f + i * 1.9f) - 0.8f) * 0.8f;
            Vec3[] path = new Vec3[17];
            for (int j = 0; j < path.length; j++) {
                float t = j / 16f, down = 1 - k;                                              // they come down out of nowhere
                path[j] = low.add(0.16 * t * Mth.sin(age * 0.05f + i * 2 + t * 2) + jerk * 0.15 * Mth.sin(t * 9 + age), tall * t + down * tall * (1 - t), 0.16 * t * Mth.cos(age * 0.043f + i + t * 2));
            }
            strings.add(path);
        }
        thread(f, strings, age, 0.95f * k, 0);
        if (PowerLooksRender.crowd && age > 26) return;
        BufferBuilder b = fog();
        Vec3 head = e.getPosition(partial).add(0, e.getEyeHeight(), 0);
        for (int i = 0; i < 5; i++) {                                                         // it goes into the head, and stays there
            float a = i * Mth.TWO_PI / 5 + age * 0.03f, r = w * (0.42f + 1.1f * (1 - PowerLooksRender.smooth(age / 22f)));
            curl(b, f, head.add(Mth.cos(a) * r, 0.1 * Mth.sin(age * 0.05f + i), Mth.sin(a) * r), w * 1.25f, a * 0.7f, i, (0.28f + 0.5f * Math.max(0, 1 - age / 26f)) * k);
        }
        CastleScenery.end(b);
    }

    // ---- Grafting and everything else that hangs by a thread --------------------------------------------------------------------------------------
    static void threads(Minecraft mc, CastleScenery.Frame f, Entity e, PowerLooks.Shown s, float age, float left, float partial, boolean self) {
        float fade = Math.min(1, left / 8f);
        Vec3 side = sideways(e, partial), hand = self ? e.getEyePosition(partial).add(e.getViewVector(partial).scale(0.7)).add(side.scale(-0.4)).add(0, -0.62, 0) : tied(e, 1, partial);
        java.util.List<Vec3[]> all = new java.util.ArrayList<>();
        if (s.others().isEmpty()) {                                                           // drawn from you to the ground around: whoever touches one
            for (int i = 0; i < 11; i++) {
                float a = i * Mth.TWO_PI / 11 + PowerLooksRender.hash(i, 173), far = (2.6f + 2 * PowerLooksRender.hash(i, 174)) * PowerLooksRender.smooth((age - i * 0.5f) / 9f);
                Vec3 from = tied(e, self ? 5 + i % 2 : i % 7, partial), to = e.getPosition(partial).add(Mth.cos(a) * far, 0.03, Mth.sin(a) * far);
                Vec3[] path = new Vec3[13];
                for (int j = 0; j < path.length; j++) path[j] = from.lerp(to, j / 12.0).add(0, 0.02 * Mth.sin(j * 1.1f + age * 1.9f) * Math.max(0, 1 - age / 24f), 0);
                all.add(path);
            }
            thread(f, all, age, 0.95f * fade, 0.45f * fade);
        }
        for (int id : s.others()) {
            Entity o = mc.level.getEntity(id);
            if (o == null) continue;
            float reach = PowerLooksRender.smooth(age / 5f), tight = PowerLooksRender.smooth((age - 4) / 5f);
            all.clear();
            for (int i = 0; i < 7; i++) {
                Vec3 to = tied(o, i, partial), from = hand.add(side.scale((i - 3) * 0.035)).add(0, (i % 3) * 0.03, 0);
                Vec3[] path = new Vec3[25];
                for (int j = 0; j < path.length; j++) {
                    float t = j / 24f * reach, arc = Mth.sin(t * Mth.PI), loose = arc * (1 - tight), hum = 0.05f * arc * Mth.sin(age * 2.6f + i) * Math.max(0, 1 - (age - 9) / 9f) * tight;
                    path[j] = from.lerp(to, t).add(loose * 0.5 * Mth.sin(t * 8 + i * 2), loose * (0.9 * Mth.cos(t * 5 + i) + 0.4) + hum, loose * 0.5 * Mth.cos(t * 7 + i * 3));
                }
                all.add(path);
            }
            thread(f, all, age, fade, fade, self ? 0.12f : 1);
            float hit = age - 8;
            if (hit > 0 && hit < 20) {
                BufferBuilder b = fog();
                for (int i = 0; i < 5; i++) curl(b, f, PowerLooksRender.chest(o, partial).add(PowerLooksRender.flat(f, i * 1.3f).scale(hit * 0.03)), o.getBbWidth() * 1.6f + hit * 0.09f, i + hit * 0.03f, i, 0.5f * (1 - hit / 20f));
                CastleScenery.end(b);
            }
        }
    }

    // ---- a wish: the fog closes, and when it parts it is so -------------------------------------------------------------------------------------------
    static void wish(CastleScenery.Frame f, Vec3 at, float age, float left) {
        float in = PowerLooksRender.smooth(age / 20f), out = PowerLooksRender.smooth((age - 30) / 34f), fade = Math.min(1, left / 20f) * (1 - out);
        BufferBuilder b = fog();
        for (int i = 0; i < 46; i++) {
            float a = i * 2.4f + age * 0.016f * (i % 2 == 0 ? 1 : 0.6f), wide = 1.4f + 2.2f * PowerLooksRender.hash(i, 175), r = Mth.lerp(in, 9.5f, wide) + 7 * out;
            double y = 1.35 + (i % 4) * 0.75 + 0.6 * PowerLooksRender.hash(i, 176) + out * 0.5;
            curl(b, f, at.add(Mth.cos(a) * r, y, Mth.sin(a) * r), 3.2f + 1.6f * PowerLooksRender.hash(i, 177) + 2 * out, a * 0.4f + age * 0.008f, i, 0.62f * in * fade);
        }
        CastleScenery.end(b);
        float line = PowerLooksRender.smooth((age - 22) / 5f) * (1 - PowerLooksRender.smooth((age - 32) / 14f));
        RenderSystem.setShaderTexture(0, PowerLooksRender.PUFF);
        PowerLooksRender.glowing();
        b = CastleScenery.begin();
        if (line > 0) {                                                                       // one stroke of light, as thin as a needle
            Vec3 mid = at.add(0, 1.4, 0);
            for (int i = 0; i < 2; i++) {
                float high = (i == 0 ? 13 : 1.4f) * line, width = 0.30f * line;
                PowerLooksRender.strip(b, f, new Vec3[]{mid, mid.add(0, high, 0)}, width, 0.02f, 0, 1f, 0.97f, 0.9f, line, 0);
            }
            for (int i = 0; i < 2; i++) PowerLooksRender.strip(b, f, new Vec3[]{mid, mid.add(PowerLooksRender.flat(f, i * Mth.PI).scale(2.6 * line))}, 0.16f * line, 0.01f, 0, 1f, 0.97f, 0.9f, line, 0);
            PowerLooksRender.glow(b, f, mid, 1.5f * line, 1f, 0.97f, 0.9f, line);
        }
        for (int i = 0; i < 40; i++) {                                                        // what is left of it rises
            float t = (age - 30 - 16 * PowerLooksRender.hash(i, 178)) / (30 + 14 * PowerLooksRender.hash(i, 179));
            if (t <= 0 || t >= 1) continue;
            float a = PowerLooksRender.hash(i, 180) * Mth.TWO_PI, r = 3.6f * Mth.sqrt(PowerLooksRender.hash(i, 181));
            PowerLooksRender.glow(b, f, at.add(Mth.cos(a) * r, 0.2 + 3.4 * t, Mth.sin(a) * r), 0.05f + 0.05f * PowerLooksRender.hash(i, 182), 1f, 0.96f, 0.86f, 0.85f * Mth.sin(t * Mth.PI));
        }
        CastleScenery.end(b);
    }

    // ---- life or luck given: lights that rise ------------------------------------------------------------------------------------------------------------
    static void blessed(CastleScenery.Frame f, Entity e, float age, float left, float partial) {
        float w = Math.max(0.6f, e.getBbWidth()), h = e.getBbHeight();
        Vec3 foot = e.getPosition(partial);
        RenderSystem.setShaderTexture(0, PowerLooksRender.PUFF);
        PowerLooksRender.glowing();
        BufferBuilder b = CastleScenery.begin();
        for (int i = 0; i < 22; i++) {
            float t = (age - 16 * PowerLooksRender.hash(i, 190)) / (18 + 10 * PowerLooksRender.hash(i, 191));
            if (t <= 0 || t >= 1) continue;
            float a = PowerLooksRender.hash(i, 192) * Mth.TWO_PI + t * 1.6f, r = w * (0.6f + 0.5f * PowerLooksRender.hash(i, 193)), shine = Mth.sin(t * Mth.PI);
            Vec3 at = foot.add(Mth.cos(a) * r, h * 1.25 * t, Mth.sin(a) * r);
            PowerLooksRender.strip(b, f, new Vec3[]{at, at.subtract(0, 0.45 * shine, 0)}, 0.05f, 0.01f, 0, 1f, 0.88f, 0.58f, 0.9f * shine, 0);
            PowerLooksRender.glow(b, f, at, 0.09f, 1f, 0.96f, 0.84f, shine);
        }
        CastleScenery.end(b);
        b = fog();
        for (int i = 0; i < 5; i++) {
            float a = i * Mth.TWO_PI / 5 + age * 0.02f;
            curl(b, f, foot.add(Mth.cos(a) * w * 0.8, 0.2, Mth.sin(a) * w * 0.8), w * 1.5f, a, i, 0.35f * Math.min(1, age / 8f) * Math.min(1, left / 16f));
        }
        CastleScenery.end(b);
    }

    // ---- the fog that rolls over the land ------------------------------------------------------------------------------------------------------------------
    static void fogBank(CastleScenery.Frame f, PowerLooks.Shown s, float age, float left) {
        float t = age / (age + left), far = Math.abs(s.size()), way = s.size() < 0 ? 1 - PowerLooksRender.smooth(t * 1.2f) : PowerLooksRender.smooth(t * 1.1f);
        float front = Math.max(1.5f, far * way), thick = Math.min(1, age / 5f) * Math.min(1, left / 18f);
        int n = Mth.clamp((int) (front * 2.4f), 12, 96);
        float size = Math.max(4f, front * Mth.TWO_PI / n * 2.4f);
        BufferBuilder b = fog();
        for (int row = 0; row < 3; row++) for (int i = 0; i < n; i++) {
            float a = (i + row * 0.5f) * Mth.TWO_PI / n, r = front - row * 2.2f + 1.5f * PowerLooksRender.hash(i, 195 + row);
            if (r < 0) continue;
            Vec3 at = s.at().add(Mth.cos(a) * r, size * 0.40 + 1.7 * row * PowerLooksRender.hash(i, 198) + 0.3 * Mth.sin(age * 0.1f + i), Mth.sin(a) * r);
            float near = Mth.clamp((f.distance(at.x, at.y, at.z) - 2) / 9f, 0, 1);               // never a white screen
            curl(b, f, at, size * (0.8f + 0.5f * PowerLooksRender.hash(i, 199)), i + age * 0.02f, i + row, (0.6f - 0.14f * row) * thick * near);
        }
        CastleScenery.end(b);
    }

    // ---- a breath of fog where something came or went -------------------------------------------------------------------------------------------------
    static void mist(CastleScenery.Frame f, PowerLooks.Shown s, float age, float left) {
        float t = Math.min(1, age / 26f), open = 1 - (1 - t) * (1 - t);
        BufferBuilder b = fog();
        for (int i = 0; i < 8; i++) {
            float a = i * 2.4f + 0.5f * open, r = s.size() * (0.2f + 0.65f * open) * (0.5f + 0.5f * PowerLooksRender.hash(i, 183));
            Vec3 at = s.at().add(Mth.cos(a) * r, (PowerLooksRender.hash(i, 184) - 0.5) * s.size() * 1.3 + 0.5 * t, Mth.sin(a) * r);
            curl(b, f, at, s.size() * (0.9f + 0.9f * open), a + 0.6f * open, i, 0.8f * (1 - t) * Math.min(1, age / 2f));
        }
        CastleScenery.end(b);
    }

    // ---- fate that jams: the river that carries everybody has stopped ---------------------------------------------------------------------------------
    static void jammed(CastleScenery.Frame f, Entity e, float age, float left, float partial) {
        float k = PowerLooksRender.smooth(age / 8f) * Math.min(1, left / 8f), w = Math.max(0.6f, e.getBbWidth()), h = e.getBbHeight(), beat = age % 26;
        float tug = beat < 8 ? PowerLooksRender.smooth(beat / 7f) * 0.5f : 0.5f * Math.max(0, 1 - (beat - 8) / 3f), flow = age < 16 ? -(16 - age) * (16 - age) * 0.03f : tug;
        float shake = beat >= 8 && beat < 12 && age > 16 ? (12 - beat) * 0.012f : 0, gold = Math.max(0, 1 - age / 34f) * 0.75f + 0.25f * (beat < 9 ? beat / 9f : 0);
        Vec3 foot = e.getPosition(partial);
        RenderSystem.setShaderTexture(0, PowerLooksRender.PUFF);
        for (int pass = 0; pass < 2; pass++) {
            if (pass == 0) RenderSystem.defaultBlendFunc();
            else PowerLooksRender.glowing();
            BufferBuilder b = CastleScenery.begin();
            for (int i = 0; i < 13; i += PowerLooksRender.crowd ? 3 : 1) {
                float start = PowerLooksRender.hash(i, 185) * Mth.TWO_PI + flow * (0.7f + 0.6f * PowerLooksRender.hash(i, 186)), len = 1.3f + 1.9f * PowerLooksRender.hash(i, 187);
                float r = w * 0.35f + 0.3f + 0.35f * PowerLooksRender.hash(i, 188), y = h * (0.08f + 0.92f * i / 13f), torn = age < 16 ? 0 : 0.10f * w * (PowerLooksRender.hash(i, 189) - 0.5f);
                Vec3[] path = new Vec3[15];
                for (int j = 0; j < path.length; j++) {
                    float t = j / 14f, a = start + len * t, off = r + 0.05f * w * Mth.sin(a * 3 + i) + (j > 7 ? torn : 0);
                    path[j] = foot.add(Mth.cos(a) * off + shake * Mth.sin(age * 9 + i), y + 0.07 * h * Mth.sin(a * 2 + i * 1.3f) + (j > 7 ? torn * 0.6 : 0), Mth.sin(a) * off);
                }
                float red = Mth.lerp(gold, 0.50f, 1f), green = Mth.lerp(gold, 0.53f, 0.80f), blue = Mth.lerp(gold, 0.60f, 0.40f);
                if (pass == 0) PowerLooksRender.strip(b, f, path, 0.15f, 0.03f, 0, 0.03f, 0.03f, 0.05f, 0.95f * k, 0.5f * k);
                else PowerLooksRender.strip(b, f, path, 0.06f, 0.02f, 0, red, green, blue, k, 0.4f * k);
            }
            CastleScenery.end(b);
        }
        if (PowerLooksRender.crowd) return;
        BufferBuilder b = fog();
        for (int i = 0; i < 6; i++) {
            float a = i * Mth.TWO_PI / 6 + 0.4f;
            curl(b, f, foot.add(Mth.cos(a) * w * 0.9, 0.25 + 0.1 * i, Mth.sin(a) * w * 0.9), Math.min(1.7f, w * 1.5f), a, i, 0.24f * k);
        }
        CastleScenery.end(b);
    }

    // ---- pale selves -----------------------------------------------------------------------------------------------------------------------------------
    /** Where somebody was, the latest first. */
    private static final class Trail {
        private final java.util.ArrayDeque<Vec3> places = new java.util.ArrayDeque<>();
        private int tick = -1;
    }

    private static final java.util.Map<Integer, Trail> WAS = new java.util.HashMap<>();
    private static final int BEHIND = 4, IMAGES = 5;

    static void doubles(Minecraft mc, CastleScenery.Frame f, Entity e, PowerLooks.Shown s, long now, float age, float left, float partial) {
        boolean self = e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
        float k = PowerLooksRender.smooth(age / 8f) * Math.min(1, left / 10f);
        Vec3 at = e.getPosition(partial), side = sideways(e, partial), back = new Vec3(side.z, 0, -side.x);
        switch (s.kind()) {
            case FOOLED -> {                                                                  // the one who knew better is drawn back in
                float apart = 1 - PowerLooksRender.smooth(age / 16f);
                if (!self && apart > 0) for (int i = -1; i <= 1; i += 2)
                    PaleDoubles.draw(e, f, at.add(side.scale(i * apart * (0.4 + e.getBbWidth() * 0.9))), partial, 0.75f, 0.79f, 0.86f, 0.5f * apart + 0.15f);
            }
            case TALES -> {
                int n = Mth.clamp(Math.round(s.size()), 1, PowerLooksRender.crowd ? 1 : 4);
                if (!self) for (int i = 0; i < n; i++) {                                           // they stand behind, each a little less sure than the last
                    double out = (i % 2 == 0 ? 1 : -1) * (1.05 + 0.75 * (i / 2)) * Math.max(0.7, e.getBbWidth()), far = 0.35 + 0.3 * i;
                    PaleDoubles.draw(e, f, at.add(side.scale(out + 0.05 * Mth.sin((float) now * 0.05f + i))).add(back.scale(far)), partial, 0.74f, 0.78f, 0.86f, (0.40f - 0.07f * i) * (e == mc.getCameraEntity() ? 0.6f : 1) * Math.max(0.4f, k));
                }
                if (age < 16 && age > 0 && s.at().distanceToSqr(at) < 4096)                       // the one that was struck never was
                    PaleDoubles.draw(e, f, s.at().add(0, age * 0.03, 0), partial, 0.9f, 0.93f, 1f, 0.55f * (1 - age / 16f));
            }
            case AFTERIMAGES -> {
                WAS.keySet().removeIf(id -> !PowerLooks.CLIENT.containsKey(PowerLooks.Kind.AFTERIMAGES + ":" + id));
                Trail trail = WAS.computeIfAbsent(e.getId(), id -> new Trail());
                var was = trail.places;
                if (trail.tick != e.tickCount) {
                    trail.tick = e.tickCount;
                    was.addFirst(e.position());
                }
                while (was.size() > BEHIND * IMAGES + 1) was.removeLast();
                if (self) return;
                int i = 0;
                for (Vec3 there : was) {
                    int image = i / BEHIND;
                    if (i++ % BEHIND != 0 || image == 0) continue;
                    double sway = 0.16 * image * Mth.sin((float) now * 0.09f - image * 0.7f);               // even who stands still is not quite in one place
                    PaleDoubles.draw(e, f, there.add(side.scale(sway)), partial, 0.70f, 0.80f, 0.95f, 0.50f * (1 - image / (IMAGES + 1f)) * k);
                }
            }
            default -> {}
        }
    }

    /** The fog the pale selves of Fool History stand in. */
    static void tales(CastleScenery.Frame f, Entity e, PowerLooks.Shown s, float age, float left, float partial) {
        float k = Math.min(1, left / 10f), w = Math.max(0.7f, e.getBbWidth());
        Vec3 side = sideways(e, partial), back = new Vec3(side.z, 0, -side.x), at = e.getPosition(partial).add(back.scale(0.7 * w));
        BufferBuilder b = fog();
        for (int i = 0; i < 9; i++) {
            float a = i * Mth.TWO_PI / 9 + (e.tickCount + partial) * 0.012f;
            curl(b, f, at.add(Mth.cos(a) * w * 1.15, 0.18 + 0.12 * (i % 3), Mth.sin(a) * w * 1.15), w * 1.9f, a * 0.5f, i, 0.34f * k);
        }
        if (age < 22) for (int i = 0; i < 7; i++) {
            float a = i * 2.4f, t = age / 22f;
            curl(b, f, s.at().add(Mth.cos(a) * 0.9 * t, e.getBbHeight() * (0.2 + 0.11 * i) + t * 0.5, Mth.sin(a) * 0.9 * t), 1.2f + 1.4f * t, a + t, i, 0.75f * (1 - t));
        }
        CastleScenery.end(b);
    }
}
