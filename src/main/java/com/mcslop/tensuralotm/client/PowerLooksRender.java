package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.PowerLooks;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Draws what {@link PowerLooks} lists, one method to a look. */
public final class PowerLooksRender {
    private PowerLooksRender() {}

    static final ResourceLocation PUFF = TensuraLotm.id("textures/misc/fog_puff.png");
    static final ResourceLocation MIST = TensuraLotm.id("textures/misc/mist.png"), DOOR = TensuraLotm.id("textures/misc/maze_door.png");

    /** The directions of something that stands turned and tilted in the world. */
    record Axes(Vec3 right, Vec3 up, Vec3 out) {
        Vec3 at(Vec3 from, double x, double y, double z) {
            return from.add(right.x * x + up.x * y + out.x * z, right.y * x + up.y * y + out.y * z, right.z * x + up.z * y + out.z * z);
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (PowerLooks.CLIENT.isEmpty() || event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PowerLooks.CLIENT.values().removeIf(s -> s.until() < now);
        CastleScenery.Frame f = CastleScenery.frame(event);
        int near = 0;
        for (PowerLooks.Shown s : PowerLooks.CLIENT.values()) if (s.entity() >= 0 && seen(mc, event, s)) near++;
        crowd = near > 20;
        for (PowerLooks.Shown s : PowerLooks.CLIENT.values()) {                  // first: creatures leave their own state behind
            Entity e = s.entity() < 0 ? null : mc.level.getEntity(s.entity());
            if (e == null || kept(mc, s) || !seen(mc, event, s)) continue;
            if (s.kind() == PowerLooks.Kind.SOUL) PathLooksRender.spirit(mc, f, e, s, now - s.since() + partial, s.until() - now - partial, partial);
            else if (s.kind() == PowerLooks.Kind.BUG || s.kind() == PowerLooks.Kind.SKIPPED) RuleLooksRender.doubles(mc, f, e, s, now - s.since() + partial, s.until() - now - partial, partial);
            else FoolLooksRender.doubles(mc, f, e, s, now, now - s.since() + partial, s.until() - now - partial, partial);
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        CastleScenery.fogShader();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.depthMask(true);                                         // the solid ones first
        for (PowerLooks.Shown s : PowerLooks.CLIENT.values()) {
            if (kept(mc, s)) continue;
            float age = now - s.since() + partial, left = s.until() - now - partial;
            if (s.kind() == PowerLooks.Kind.DOORS) doors(mc.level, f, s, age, left);
            if (s.kind() == PowerLooks.Kind.HALL) FoolLooksRender.hall(f, s, age, left);
            if (s.kind() == PowerLooks.Kind.REALM) FoolLooksRender.realm(mc, f, s, age, left, true);
        }
        RenderSystem.depthMask(false);
        for (PowerLooks.Shown s : PowerLooks.CLIENT.values()) {
            float age = now - s.since() + partial, left = s.until() - now - partial;
            Entity e = s.entity() < 0 ? null : mc.level.getEntity(s.entity());
            if (s.entity() >= 0 && e == null || kept(mc, s) || !seen(mc, event, s)) continue;
            boolean self = e != null && e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            switch (s.kind()) {
                case FOOLED -> {
                    if (!self) FoolLooksRender.fooled(f, e, age, left, partial);
                }
                case THREAD -> FoolLooksRender.threads(mc, f, e, s, age, left, partial, self);
                case WISH -> FoolLooksRender.wish(f, e == null ? s.at() : e.getPosition(partial), age, left);
                case FOG_BANK -> FoolLooksRender.fogBank(f, s, age, left);
                case MIST -> FoolLooksRender.mist(f, s, age, left);
                case DOORS -> doorLight(mc.level, f, s, age, left);
                case HALL -> FoolLooksRender.hallLight(f, s, age, left);
                case REALM -> FoolLooksRender.realm(mc, f, s, age, left, false);
                case PATH -> FoolLooksRender.path(f, e, age, left, partial);
                case BLESSED -> FoolLooksRender.blessed(f, e, age, left, partial);
                case JAMMED -> {
                    if (!self) FoolLooksRender.jammed(f, e, age, left, partial);
                }
                case TALES -> FoolLooksRender.tales(f, e, s, age, left, partial);
                case GRAVE -> PathLooksRender.grave(f, s, age, left);
                case SOUL -> PathLooksRender.soul(mc, f, e, s, age, left, partial);
                case PALE -> PathLooksRender.pale(mc, f, s, age, left);
                case ENDPOINT -> PathLooksRender.endpoint(mc, f, e, s, age, left, partial);
                case ENDED -> PathLooksRender.ended(f, e, age, left, partial);
                case BUG -> RuleLooksRender.bug(mc, f, e, age, left, partial);
                case SKIPPED -> RuleLooksRender.skipped(mc, f, e, s, age, partial);
                case BORROWED -> RuleLooksRender.borrowed(mc, f, e, s, age, left, partial);
                case YEARS -> RuleLooksRender.years(mc, f, e, s, age, left, partial);
                case ENTROPY -> RuleLooksRender.entropy(f, e, s, age, left, partial);
                case LAW -> RuleLooksRender.law(mc, f, s, age, left);
                case RETURN -> RuleLooksRender.returns(mc, f, e, age, left, partial);
                case INCITED -> RuleLooksRender.incited(mc, f, e, s, age, left, partial);
                case DESCEND -> RuleLooksRender.descend(f, s, age, left);
                case HIDDEN, LOOPED, AFTERIMAGES -> {}
            }
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /** Many looks at once: each is drawn with less. */
    static boolean crowd;

    /** Those on somebody are left out where nobody looks. Threads lead elsewhere, and what lies on the land is wide. */
    private static boolean seen(Minecraft mc, RenderLevelStageEvent event, PowerLooks.Shown s) {
        Entity e = s.entity() < 0 ? null : mc.level.getEntity(s.entity());
        return e == null || s.kind() != PowerLooks.Kind.FOOLED && s.kind() != PowerLooks.Kind.JAMMED && s.kind() != PowerLooks.Kind.TALES && s.kind() != PowerLooks.Kind.AFTERIMAGES && s.kind() != PowerLooks.Kind.SOUL && s.kind() != PowerLooks.Kind.ENDED
                || event.getFrustum().isVisible(e.getBoundingBox().inflate(3).expandTowards(0, 6, 0));
    }

    /** What happens behind the curtain of mysteries is not seen from outside. */
    private static boolean kept(Minecraft mc, PowerLooks.Shown s) {
        if (mc.player == null || s.kind() == PowerLooks.Kind.REALM) return false;
        Entity e = s.entity() < 0 ? null : mc.level.getEntity(s.entity());
        return PowerLooks.behindCurtain(e == null ? s.at() : e.position(), mc.player);
    }

    // ---- what they are drawn with --------------------------------------------------------------------------------------------------------
    static void glowing() {
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
    }

    static float hash(int i, int salt) {
        return CastleScenery.hash(i, salt);
    }

    static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static void vertex(BufferBuilder b, CastleScenery.Frame f, Vec3 p, float u, float v, float red, float green, float blue, float alpha) {
        b.addVertex((float) (p.x - f.x()), (float) (p.y - f.y()), (float) (p.z - f.z())).setUv(u, v)
                .setColor(Mth.clamp(red, 0, 1), Mth.clamp(green, 0, 1), Mth.clamp(blue, 0, 1), Mth.clamp(alpha, 0, 1));
    }

    /** From the lower left corner round to the upper left one. */
    static void quad(BufferBuilder b, CastleScenery.Frame f, Vec3 p, Vec3 q, Vec3 r, Vec3 s, float u0, float v0, float u1, float v1, float red, float green, float blue, float alpha) {
        vertex(b, f, p, u0, v1, red, green, blue, alpha);
        vertex(b, f, q, u1, v1, red, green, blue, alpha);
        vertex(b, f, r, u1, v0, red, green, blue, alpha);
        vertex(b, f, s, u0, v0, red, green, blue, alpha);
    }

    /** A band along a path that always turns to the viewer. With {@code links} the picture repeats that often to a block, else it is a soft line. */
    static void strip(BufferBuilder b, CastleScenery.Frame f, Vec3[] path, float width0, float width1, float links, float red, float green, float blue, float alpha0, float alpha1) {
        int n = path.length - 1;
        Vec3 eye = new Vec3(f.x(), f.y(), f.z()), before = null;
        float along = 0, v0 = 0;
        for (int i = 0; i <= n; i++) {
            Vec3 way = path[Math.min(n, i + 1)].subtract(path[Math.max(0, i - 1)]), side = way.cross(eye.subtract(path[i]));
            side = side.lengthSqr() < 1e-9 ? before == null ? new Vec3(0, 0.5, 0) : before : side.normalize();
            if (i > 0) along += (float) path[i].distanceTo(path[i - 1]);
            float v = links > 0 ? along * links : 0.5f;
            if (before != null) {
                float t0 = (i - 1) / (float) n, t1 = i / (float) n, w0 = Mth.lerp(t0, width0, width1) / 2, w1 = Mth.lerp(t1, width0, width1) / 2;
                float a0 = Mth.lerp(t0, alpha0, alpha1), a1 = Mth.lerp(t1, alpha0, alpha1);
                vertex(b, f, path[i - 1].subtract(before.scale(w0)), 0, v0, red, green, blue, a0);
                vertex(b, f, path[i - 1].add(before.scale(w0)), 1, v0, red, green, blue, a0);
                vertex(b, f, path[i].add(side.scale(w1)), 1, v, red, green, blue, a1);
                vertex(b, f, path[i].subtract(side.scale(w1)), 0, v, red, green, blue, a1);
            }
            before = side;
            v0 = v;
        }
    }

    static void glow(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float size, float red, float green, float blue, float alpha) {
        CastleScenery.sprite(b, f, at.x, at.y, at.z, size, size, 0, red, green, blue, alpha);
    }

    /** A ring lying flat, brightest in its middle. */
    static void flatRing(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float in, float out, float red, float green, float blue, float alpha) {
        int n = 56;
        float mid = (in + out) / 2;
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
            for (int k = 0; k < 2; k++) {
                float r0 = k == 0 ? in : mid, r1 = k == 0 ? mid : out, s0 = k == 0 ? 0 : alpha, s1 = k == 0 ? alpha : 0;
                vertex(b, f, at.add(Mth.cos(a0) * r0, 0, Mth.sin(a0) * r0), 0.5f, 0.5f, red, green, blue, s0);
                vertex(b, f, at.add(Mth.cos(a1) * r0, 0, Mth.sin(a1) * r0), 0.5f, 0.5f, red, green, blue, s0);
                vertex(b, f, at.add(Mth.cos(a1) * r1, 0, Mth.sin(a1) * r1), 0.5f, 0.5f, red, green, blue, s1);
                vertex(b, f, at.add(Mth.cos(a0) * r1, 0, Mth.sin(a0) * r1), 0.5f, 0.5f, red, green, blue, s1);
            }
        }
    }

    /** One curl of fog, turned to the viewer. */
    static void curl(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float size, float roll, int which, float red, float green, float blue, float alpha) {
        if (alpha < 0.004f) return;
        Vec3 x = flat(f, roll).scale(size / 2), y = flat(f, roll + Mth.HALF_PI).scale(size / 2);
        float u = (which & 1) * 0.5f, v = (which >> 1 & 1) * 0.5f;
        quad(b, f, at.subtract(x).subtract(y), at.add(x).subtract(y), at.add(x).add(y), at.subtract(x).add(y), u, v, u + 0.5f, v + 0.5f, red, green, blue, alpha);
    }

    static Vec3 chest(Entity e, float partial) {
        return e.getPosition(partial).add(0, e.getBbHeight() * 0.62, 0);
    }

    /** A direction in the plane of whoever looks. */
    static Vec3 flat(CastleScenery.Frame f, float turn) {
        float c = Mth.cos(turn), s = Mth.sin(turn);
        return new Vec3(f.right().x * c + f.up().x * s, f.right().y * c + f.up().y * s, f.right().z * c + f.up().z * s);
    }

    // ---- the ground ------------------------------------------------------------------------------------------------------------------------
    /** Measures the ground under a look once, over a square of {@code half} blocks to each side. */
    static float[] ground(Level level, PowerLooks.Shown s, double half) {
        float[] g = s.ground();
        int n = PowerLooks.GROUND;
        if (g[g.length - 1] > 0) return g;
        for (int i = 0; i <= n; i++) {
            for (int k = 0; k <= n; k++) {
                double x = s.at().x + (i / (double) n * 2 - 1) * half, z = s.at().z + (k / (double) n * 2 - 1) * half;
                g[i * (n + 1) + k] = top(level, x, s.at().y, z);
            }
        }
        g[g.length - 1] = 1;
        return g;
    }

    private static float top(Level level, double x, double y, double z) {
        boolean open = false;
        for (int up = 5; up >= -7; up--) {
            BlockPos at = BlockPos.containing(x, y + up, z);
            VoxelShape shape = level.getBlockState(at).getCollisionShape(level, at);
            if (shape.isEmpty()) open = true;
            else if (open) return (float) (at.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) - y);
        }
        return 0;
    }

    static double high(float[] g, double u, double v) {
        int n = PowerLooks.GROUND, i = Mth.clamp((int) Math.round(u * n), 0, n), k = Mth.clamp((int) Math.round(v * n), 0, n);
        return g[i * (n + 1) + k];
    }

    // ---- Doors upon Doors ---------------------------------------------------------------------------------------------------------------------------------------
    private static final int RING = 14, INNER = 6;

    /** Where a door stands, how big it is, and how far it is open; below zero, it is not there yet. */
    private record Stand(Vec3 foot, Axes axes, float size, float open) {}

    private static Stand stand(Level level, PowerLooks.Shown s, int i, float age, float left) {
        double half = s.size() * 1.25;
        float[] g = ground(level, s, half);
        boolean inner = i >= RING;
        float r = s.size() * (inner ? 0.52f : 1.04f), a = inner ? (i - RING) * Mth.TWO_PI / INNER + 0.3f + age * 0.004f : i * Mth.TWO_PI / RING;
        float risen = smooth((age - (inner ? 14 : 0) - (i % RING) * 1.1f) / 16f) * smooth(left / 14f);
        double x = Mth.cos(a) * r, z = Mth.sin(a) * r, y = high(g, x / half * 0.5 + 0.5, z / half * 0.5 + 0.5);
        Vec3 out = new Vec3(Mth.cos(a), 0, Mth.sin(a)), up = new Vec3(0, 1, 0), right = new Vec3(-out.z, 0, out.x);
        float lean = inner ? 0.14f * Mth.sin(age * 0.03f + i) : 0;
        Axes axes = new Axes(right.scale(Mth.cos(lean)).add(0, Mth.sin(lean), 0), up.scale(Mth.cos(lean)).subtract(right.scale(Mth.sin(lean))), out);
        float size = (inner ? 0.72f : 1.0f + 0.12f * (i % 3)) * (0.3f + 0.7f * risen), open = 0.5f + 0.5f * Mth.sin(age * 0.045f + i * 2.4f);
        double sink = (1 - risen) * -4.2 + (inner ? 1.4 + 0.5 * Mth.sin(age * 0.04f + i * 2) : 0);
        return new Stand(s.at().add(x, y + sink, z), axes, size, risen < 0.05f ? -1 : open * open * 1.25f);
    }

    private static void box(BufferBuilder b, CastleScenery.Frame f, Vec3 o, Axes a, double x0, double x1, double y0, double y1, double z0, double z1, float u0, float v0, float u1, float v1) {
        Vec3[] p = new Vec3[8];
        for (int i = 0; i < 8; i++) p[i] = a.at(o, (i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1);
        float edge = u0 + (u1 - u0) * 0.08f;
        quad(b, f, p[0], p[1], p[3], p[2], u0, v0, u1, v1, 0.92f, 0.92f, 0.96f, 1);
        quad(b, f, p[5], p[4], p[6], p[7], u0, v0, u1, v1, 0.92f, 0.92f, 0.96f, 1);
        quad(b, f, p[4], p[0], p[2], p[6], u0, v0, edge, v1, 0.6f, 0.6f, 0.7f, 1);
        quad(b, f, p[1], p[5], p[7], p[3], u0, v0, edge, v1, 0.6f, 0.6f, 0.7f, 1);
        quad(b, f, p[2], p[3], p[7], p[6], u0, v0, u1, v0 + (v1 - v0) * 0.06f, 1, 1, 1, 1);
    }

    private static void doors(Level level, CastleScenery.Frame f, PowerLooks.Shown s, float age, float left) {
        RenderSystem.setShaderTexture(0, DOOR);
        RenderSystem.defaultBlendFunc();
        BufferBuilder b = CastleScenery.begin();
        for (int i = 0; i < RING + INNER; i++) {
            Stand d = stand(level, s, i, age, left);
            if (d.open < 0) continue;
            float k = d.size, w = 0.85f * k, h = 3.1f * k, t = 0.2f * k, g = 0.14f * k, c = Mth.cos(d.open), n = Mth.sin(d.open);
            Axes a = d.axes;
            box(b, f, d.foot, a, -w - t, -w, 0, h + t, -g, g, 0.5f, 0, 0.625f, 1);
            box(b, f, d.foot, a, w, w + t, 0, h + t, -g, g, 0.5f, 0, 0.625f, 1);
            box(b, f, d.foot, a, -w - t * 1.6, w + t * 1.6, h, h + t * 1.5, -g * 1.4, g * 1.4, 0.625f, 0, 1, 0.125f);
            Axes leaf = new Axes(a.right.scale(c).add(a.out.scale(n)), a.up, a.out.scale(c).subtract(a.right.scale(n)));
            box(b, f, a.at(d.foot, -w, 0, 0), leaf, 0, w * 2, 0.03 * k, h, -0.05 * k, 0.05 * k, 0, 0, 0.5f, 1);
        }
        CastleScenery.end(b);
    }

    private static void doorLight(Level level, CastleScenery.Frame f, PowerLooks.Shown s, float age, float left) {
        BufferBuilder fog = FoolLooksRender.fog();
        for (int i = 0; i < RING + INNER; i++) {
            Stand d = stand(level, s, i, age, left);
            for (int j = -1; j <= 1 && d.size > 0.05f; j++)
                FoolLooksRender.curl(fog, f, d.axes.at(d.foot, j * 0.9f, 0.35f, 0.3f * j), 2.6f * d.size, i + j + age * 0.006f, i + j + 1, 0.45f * d.size * Math.min(1, left / 20f));
        }
        CastleScenery.end(fog);
        RenderSystem.setShaderTexture(0, PUFF);
        glowing();
        BufferBuilder b = CastleScenery.begin();
        for (int i = 0; i < RING + INNER; i++) {
            Stand d = stand(level, s, i, age, left);
            if (d.open < 0) continue;
            float k = d.size, w = 0.85f * k, h = 3.1f * k, shine = 0.25f + 0.6f * Math.min(1, d.open);
            float red = i % 3 == 0 ? 0.35f : i % 3 == 1 ? 0.55f : 0.5f, green = i % 3 == 0 ? 0.5f : i % 3 == 1 ? 0.75f : 0.38f;
            quad(b, f, d.axes.at(d.foot, -w, 0, 0), d.axes.at(d.foot, w, 0, 0), d.axes.at(d.foot, w, h, 0), d.axes.at(d.foot, -w, h, 0),
                    0.4f, 0.4f, 0.6f, 0.6f, red, green, 1, shine);                     // what lies behind it
            glow(b, f, d.axes.at(d.foot, 0, h * 0.5, 0), h * 1.5f, red, green, 1, 0.35f * shine);
            flatRing(b, f, d.axes.at(d.foot, 0, 0.12, 0), 0.1f, 1.5f * k, red, green, 1, 0.3f * shine);
        }
        CastleScenery.end(b);
        RenderSystem.defaultBlendFunc();
        b = CastleScenery.begin();
        float k = smooth(age / 30f) * smooth(left / 14f);
        for (int i = 0; i < 60; i++) {                                         // gray fog between the doors
            float a = i * Mth.TWO_PI / 60 + age * 0.0025f * (i % 2 == 0 ? 1 : -1), r = s.size() * (0.98f + 0.16f * hash(i, 101));
            CastleScenery.sprite(b, f, s.at().x + Mth.cos(a) * r, s.at().y + 0.3 + 2.2 * hash(i, 102), s.at().z + Mth.sin(a) * r, 2.6f, 1.6f, hash(i, 103), 0.66f, 0.68f, 0.76f, 0.16f * k);
        }
        CastleScenery.end(b);
    }
}
