package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.PowerLooks;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** The looks of the powers in link/DeathPowers, called from {@link PowerLooksRender}. Death is black fog, bone and a little pale gold. */
public final class PathLooksRender {
    private PathLooksRender() {}

    private static final ResourceLocation DRAIN = TensuraLotm.id("shaders/post/drain.json");
    /** Bone, and the gold of old coins. */
    private static final float BONE_R = 0.90f, BONE_G = 0.87f, BONE_B = 0.77f, GOLD_R = 0.86f, GOLD_G = 0.72f, GOLD_B = 0.42f;

    private static float smooth(float t) {
        return PowerLooksRender.smooth(t);
    }

    private static float hash(int i, int salt) {
        return PowerLooksRender.hash(i, salt);
    }

    private static void black(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float size, float roll, int which, float alpha) {
        PowerLooksRender.curl(b, f, at, size, roll, which, 0.035f, 0.035f, 0.045f, alpha);
    }

    /** Never a black screen. */
    static float near(CastleScenery.Frame f, Vec3 at, float from, float over) {
        return Mth.clamp(((float) f.distance(at.x, at.y, at.z) - from) / over, 0, 1);
    }

    static BufferBuilder light() {
        RenderSystem.setShaderTexture(0, PowerLooksRender.PUFF);
        PowerLooksRender.glowing();
        return CastleScenery.begin();
    }

    // ---- the messenger: the ground opens for something made of bones ---------------------------------------------------------------------------
    static void grave(CastleScenery.Frame f, PowerLooks.Shown s, float age, float left) {
        float open = smooth(age / 10f) * smooth(left / 12f), r = s.size() * open;
        if (r < 0.05f) return;
        BufferBuilder b = FoolLooksRender.fog();
        for (int i = 0; i < 16; i++) {                                                     // black fog wells up and creeps outwards
            float t = (i * 0.37f + age * 0.018f) % 1, a = i * 2.4f + age * 0.012f, out = r * (0.25f + 0.85f * t);
            Vec3 at = s.at().add(Mth.cos(a) * out, 0.22 + 0.30 * hash(i, 401), Mth.sin(a) * out);
            black(b, f, at, 1.5f * open, a, i, 0.85f * (1 - t) * open * near(f, at, 0.8f, 2.5f));
        }
        CastleScenery.end(b);
        b = light();
        PowerLooksRender.flatRing(b, f, s.at().add(0, 0.05, 0), r * 0.98f, r * 1.10f, GOLD_R, GOLD_G, GOLD_B, 0.75f * open);
        PowerLooksRender.flatRing(b, f, s.at().add(0, 0.05, 0), r * 0.72f, r * 0.78f, BONE_R, BONE_G, BONE_B, 0.35f * open);
        CastleScenery.end(b);
    }

    // ---- Soul Control: the spirit is drawn out of its body ----------------------------------------------------------------------------------------
    /** Drawn with the creatures: a second, pale one that leaves the first. Size 1: it tears loose for good. */
    static void spirit(Minecraft mc, CastleScenery.Frame f, Entity e, PowerLooks.Shown s, float age, float left, float partial) {
        if (e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) return;
        Vec3 at = e.getPosition(partial), way = puller(mc, e, s, partial);
        boolean torn = s.size() >= 1;
        float out = torn ? smooth(age / 30f) : s.size() * smooth(age / 14f) * Math.min(1, left / 12f), loose = torn ? smooth((age - 30) / 16f) : 0;
        double shake = 0.05 * Mth.sin(age * 1.9f) * (1 - loose);
        Vec3 there = at.add(way.scale(out * 0.7 + loose * 1.6)).add(shake, (out * 0.75 + loose * 1.3) * e.getBbHeight() * 0.55, -shake);
        PaleDoubles.draw(e, f, there, partial, 1, 0.97f, 0.86f, 0.72f * Math.min(1, age / 5f) * (1 - loose), 11);
        if (out > 0.2f) PaleDoubles.draw(e, f, at.add(there.subtract(at).scale(0.5)), partial, 1, 0.97f, 0.86f, 0.28f * (1 - loose), 9);
    }

    /** Towards whoever pulls. */
    private static Vec3 puller(Minecraft mc, Entity e, PowerLooks.Shown s, float partial) {
        Entity by = s.others().isEmpty() || mc.level == null ? null : mc.level.getEntity(s.others().getFirst());
        Vec3 way = by == null ? Vec3.ZERO : by.getPosition(partial).subtract(e.getPosition(partial)).multiply(1, 0, 1);
        return way.lengthSqr() < 0.01 ? Vec3.ZERO : way.normalize();
    }

    /** What still ties it to the body, and the dark that takes its place. */
    static void soul(Minecraft mc, CastleScenery.Frame f, Entity e, PowerLooks.Shown s, float age, float left, float partial) {
        boolean self = e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson(), torn = s.size() >= 1;
        float on = smooth(age / 6f) * Math.min(1, left / 10f), out = torn ? smooth(age / 30f) : s.size() * smooth(age / 14f);
        if (self) {                                                                           // to them: the edge of sight goes dark
            BufferBuilder b = FoolLooksRender.fog();
            for (int i = 0; i < 14; i++) {
                float a = i * Mth.TWO_PI / 14 + age * 0.01f;
                Vec3 at = new Vec3(f.x(), f.y(), f.z()).add(PowerLooksRender.flat(f, a).scale(1.35)).add(ahead(f));
                black(b, f, at, 1.5f, a, i, 0.8f * on);
            }
            CastleScenery.end(b);
            return;
        }
        Vec3 chest = PowerLooksRender.chest(e, partial), way = puller(mc, e, s, partial), there = chest.add(way.scale(out * 0.7)).add(0, out * 0.41 * e.getBbHeight(), 0);
        float big = Math.max(0.8f, e.getBbHeight() * 0.5f);
        BufferBuilder b = FoolLooksRender.fog();
        for (int i = 0; i < 9; i++) {
            float a = i * 2.1f - age * 0.06f, r = big * (1.1f - 0.5f * ((age * 0.03f + i * 0.31f) % 1));
            black(b, f, chest.add(Mth.cos(a) * r, (hash(i, 411) - 0.6) * e.getBbHeight() * 0.8, Mth.sin(a) * r), big * 1.2f, a, i, 0.5f * on);
        }
        CastleScenery.end(b);
        b = light();
        PowerLooksRender.glow(b, f, there, big * 1.5f, BONE_R, BONE_G, BONE_B, 0.18f * on);
        for (int i = 0; i < 7; i++) {                                                          // threads of light, thin as hair, that give way one by one
            if (torn && age > 12 + i * 3) continue;
            double h = (i - 3) * 0.1 * e.getBbHeight(), w = 0.12 * Mth.sin(i * 2.4f) * e.getBbWidth();
            Vec3 from = chest.add(w, h, w), to = there.add(w * 1.4, h, w * 1.4), mid = from.lerp(to, 0.5).add(0, 0.12 * Mth.sin(age * 0.7f + i), 0);
            PowerLooksRender.strip(b, f, new Vec3[]{from, mid, to}, 0.05f, 0.05f, 0, BONE_R, BONE_G, BONE_B, 0.8f * on, 0.8f * on);
        }
        if (torn && age > 28 && age < 42) PowerLooksRender.glow(b, f, chest, big * (1 + (age - 28) * 0.14f), BONE_R, BONE_G, BONE_B, 0.35f * (1 - (age - 28) / 14f));
        CastleScenery.end(b);
    }

    private static Vec3 ahead(CastleScenery.Frame f) {
        return new Vec3(f.up().x, f.up().y, f.up().z).cross(new Vec3(f.right().x, f.right().y, f.right().z)).normalize();
    }

    // ---- the Pale World ---------------------------------------------------------------------------------------------------------------------------------
    static void pale(Minecraft mc, CastleScenery.Frame f, PowerLooks.Shown s, float age, float left) {
        float on = smooth(age / 40f) * smooth(left / 30f), r = s.size() * smooth(age / 34f);
        double half = s.size();
        float[] g = PowerLooksRender.ground(mc.level, s, half);
        BufferBuilder b = FoolLooksRender.fog();
        int n = 44;
        for (int i = 0; i < n; i++) {                                                           // fog the colour of old bone lies on the land
            float a = i * 2.39996f + age * 0.0012f, out = r * Mth.sqrt((i + 0.5f) / n);
            double x = Mth.cos(a) * out, z = Mth.sin(a) * out;
            Vec3 at = s.at().add(x, PowerLooksRender.high(g, x / half * 0.5 + 0.5, z / half * 0.5 + 0.5) + 0.7 + 0.5 * hash(i, 421), z);
            PowerLooksRender.curl(b, f, at, 6.2f, a + age * 0.003f, i, 0.74f, 0.73f, 0.69f, 0.34f * on * near(f, at, 2, 8));
        }
        for (int i = 0; i < 132; i++) {                                                         // at its edge the dark stands like a wall
            float a = i * Mth.TWO_PI / 66 + (i / 66) * 0.05f + age * (i < 66 ? 0.0012f : -0.0009f);
            double x = Mth.cos(a) * r, z = Mth.sin(a) * r, y = PowerLooksRender.high(g, x / half * 0.5 + 0.5, z / half * 0.5 + 0.5);
            Vec3 at = s.at().add(x, y + 1.0 + (i < 66 ? 1.4 : 5.2) * hash(i, 422) + (i < 66 ? 0 : 2.4), z);
            black(b, f, at, i < 66 ? 7.5f : 8.5f, i + age * 0.006f, i, (i < 66 ? 0.85f : 0.55f) * on * near(f, at, 2, 7));
        }
        CastleScenery.end(b);
        Vec3 sun = s.at().add(0, 30, 0), eye = new Vec3(f.x(), f.y(), f.z());                    // a dead sun: black, with a rim of pale light
        float size = 7.5f * smooth((age - 12) / 40f);
        if (size > 0.1f) {
            b = light();
            PowerLooksRender.glow(b, f, sun, size * 4.4f, 0.80f, 0.78f, 0.70f, 0.30f * on);
            disc(b, f, sun, size * 0.94f, size * 1.07f, size * 1.55f, 1.0f, 0.97f, 0.86f, 0.95f * on);
            CastleScenery.end(b);
            RenderSystem.defaultBlendFunc();
            b = CastleScenery.begin();
            disc(b, f, sun.add(eye.subtract(sun).normalize().scale(0.2)), 0, size * 0.93f, size * 0.97f, 0.015f, 0.015f, 0.02f, on);
            CastleScenery.end(b);
        }
        RenderSystem.setShaderTexture(0, PowerLooksRender.PUFF);
        RenderSystem.defaultBlendFunc();
        b = CastleScenery.begin();
        for (int i = 0; i < 150; i++) {                                                          // ash falls round whoever looks, as far as the place reaches
            double x = f.x() + (hash(i, 423) - 0.5) * 26 + 0.8 * Mth.sin(age * 0.02f + i), z = f.z() + (hash(i, 424) - 0.5) * 26 + 0.8 * Mth.cos(age * 0.017f + i);
            if ((x - s.at().x) * (x - s.at().x) + (z - s.at().z) * (z - s.at().z) > r * r) continue;
            double y = f.y() + 7 - (hash(i, 425) * 14 + age * (0.03 + 0.03 * hash(i, 426))) % 14;
            float shade = hash(i, 427) < 0.3f ? 0.12f : 0.82f;
            PowerLooksRender.glow(b, f, new Vec3(x, y, z), 0.07f + 0.07f * hash(i, 428), shade, shade, shade * 0.95f, 0.85f * on);
        }
        CastleScenery.end(b);
    }

    /** A disc turned to the viewer: nothing inside in, full from there to mid, gone at out. */
    static void disc(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float in, float mid, float out, float red, float green, float blue, float alpha) {
        int n = 48;
        for (int i = 0; i < n; i++) {
            Vec3 p = PowerLooksRender.flat(f, i * Mth.TWO_PI / n), q = PowerLooksRender.flat(f, (i + 1) * Mth.TWO_PI / n);
            PowerLooksRender.vertex(b, f, at.add(p.scale(in)), 0.5f, 0.5f, red, green, blue, alpha);
            PowerLooksRender.vertex(b, f, at.add(q.scale(in)), 0.5f, 0.5f, red, green, blue, alpha);
            PowerLooksRender.vertex(b, f, at.add(q.scale(mid)), 0.5f, 0.5f, red, green, blue, alpha);
            PowerLooksRender.vertex(b, f, at.add(p.scale(mid)), 0.5f, 0.5f, red, green, blue, alpha);
            PowerLooksRender.vertex(b, f, at.add(p.scale(mid)), 0.5f, 0.5f, red, green, blue, alpha);
            PowerLooksRender.vertex(b, f, at.add(q.scale(mid)), 0.5f, 0.5f, red, green, blue, alpha);
            PowerLooksRender.vertex(b, f, at.add(q.scale(out)), 0.5f, 0.5f, red, green, blue, 0);
            PowerLooksRender.vertex(b, f, at.add(p.scale(out)), 0.5f, 0.5f, red, green, blue, 0);
        }
    }

    /** How far the colours are gone, and whether it is this look that has taken them. */
    private static float gone;
    private static boolean ours;

    /** LOTMCraft's own pictures before the eyes wait as long. */
    public static boolean takes() {
        return ours;
    }

    /** Whoever stands in a pale world sees no colours. */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            if (ours) mc.gameRenderer.shutdownEffect();
            ours = false;
            gone = 0;
            return;
        }
        boolean in = false;
        for (PowerLooks.Shown s : PowerLooks.CLIENT.values())
            if (s.kind() == PowerLooks.Kind.PALE && s.until() > mc.level.getGameTime() + 10 && s.at().distanceToSqr(mc.player.position()) < s.size() * s.size()) in = true;
        if (!in && !ours) return;
        gone = Mth.clamp(gone + (in ? 0.04f : -0.07f), 0, 1);
        if (in && !ours && mc.gameRenderer.currentEffect() == null && !CutsceneView.drains()) {
            try {
                mc.gameRenderer.loadEffect(DRAIN);
                ours = true;
            } catch (RuntimeException ex) {                                                     // a shader pack may forbid it
                TensuraLotm.LOGGER.warn("The colours stay: {}", ex.toString());
            }
        }
        if (!ours) return;
        if (CutsceneView.drains() || mc.gameRenderer.currentEffect() == null) {                  // somebody else has taken over
            ours = false;
            gone = 0;
        } else if (gone <= 0) {
            mc.gameRenderer.shutdownEffect();
            ours = false;
        } else mc.gameRenderer.currentEffect().setUniform("Saturation", 1 - 0.92f * smooth(gone));
    }

    // ---- the Endpoint ----------------------------------------------------------------------------------------------------------------------------------------
    /** Black water without a ripple round whoever is the end of everything, and a ring that closes. */
    static void endpoint(Minecraft mc, CastleScenery.Frame f, Entity e, PowerLooks.Shown s, float age, float left, float partial) {
        float on = smooth(age / 20f) * smooth(left / 20f);
        Vec3 foot = e.getPosition(partial).add(0, 0.04, 0);
        BufferBuilder b = FoolLooksRender.fog();
        for (int row = 0; row < 3; row++) {                                                           // it does not swirl: it lies there and breathes
            int n = 12 + row * 8;
            for (int i = 0; i < n; i++) {
                float a = i * Mth.TWO_PI / n + row * 0.4f, r = (1.3f + 1.9f * row) * on + 0.15f * Mth.sin(age * 0.04f + i);
                Vec3 at = foot.add(Mth.cos(a) * r, 0.18, Mth.sin(a) * r);
                black(b, f, at, 2.6f, a, i + row, (0.75f - 0.2f * row) * on * near(f, at, 0.8f, 3));
            }
        }
        CastleScenery.end(b);
        b = light();
        float wide = s.size() * (1 - smooth(age / 26f));                                                // first from as far as it reaches, in to the feet
        if (wide > 0.3f) PowerLooksRender.flatRing(b, f, foot.add(0, 0.15, 0), wide * 0.97f, wide * 1.03f + 0.15f, GOLD_R, GOLD_G, GOLD_B, 0.9f);
        else {
            float beat = (age - 26) % 60 / 60f, r = 5.6f * (1 - smooth(beat));                            // then again and again, small and slow, always inwards
            PowerLooksRender.flatRing(b, f, foot, r * 0.96f, r * 1.04f + 0.04f, BONE_R, BONE_G, BONE_B, 0.55f * on * Math.min(1, beat * 5) * (1 - beat * 0.4f));
        }
        CastleScenery.end(b);
        if (e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) return;
        Vec3 back = Vec3.directionFromRotation(0, e instanceof net.minecraft.world.entity.LivingEntity l ? l.yBodyRot : e.getYRot()).scale(-0.45);
        Vec3 head = e.getPosition(partial).add(back).add(0, e.getBbHeight() * 0.95, 0);                  // a small black sun stands behind the head
        RenderSystem.defaultBlendFunc();
        b = CastleScenery.begin();
        disc(b, f, head, 0, 0.60f * on, 0.64f * on, 0.01f, 0.01f, 0.015f, 0.94f * on);
        disc(b, f, head, 0.60f * on, 0.64f * on, 0.74f * on, GOLD_R, GOLD_G, GOLD_B, on);
        CastleScenery.end(b);
    }

    /** On somebody whose healing came to nothing: light gathers, is closed in by a ring, and is out. */
    static void ended(CastleScenery.Frame f, Entity e, float age, float left, float partial) {
        Vec3 chest = PowerLooksRender.chest(e, partial);
        float big = Math.max(0.7f, e.getBbHeight() * 0.6f), t = Mth.clamp(age / 16f, 0, 1), r = big * (1 - smooth(t));
        BufferBuilder b;
        if (t < 1) {
            b = light();
            PowerLooksRender.glow(b, f, chest, r * 1.8f, BONE_R, BONE_G, BONE_B, 0.35f * t);
            disc(b, f, chest, r * 0.94f, r, r * 1.08f + 0.02f, BONE_R, BONE_G, BONE_B, 0.9f);
            CastleScenery.end(b);
        }
        b = FoolLooksRender.fog();
        for (int i = 0; i < 5; i++) black(b, f, chest.add(0.25 * Mth.cos(i * 2.4f), 0.2 * Mth.sin(i * 1.7f), 0.25 * Mth.sin(i * 2.4f)), big * (0.5f + 0.5f * t), i + age * 0.02f, i, 0.7f * smooth((age - 9) / 7f) * Math.min(1, left / 8f));
        CastleScenery.end(b);
    }
}
