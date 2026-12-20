package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.artifact.ArtifactFx;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws what {@link ArtifactFx} lists: the Sun Emblem's light, the Blood Vessel Thief drinking, the night out of Saint Selena's box with its
 * black threads, and, when a heart was given, the blue grass, the crimson moon and the fallen Nighthawks.
 */
public final class ArtifactFxRender {
    private ArtifactFxRender() {}

    private static final ResourceLocation PUFF = TensuraLotm.id("textures/misc/fog_puff.png"), GHOST = TensuraLotm.id("textures/entity/fallen_nighthawk.png"),
            HAT = TensuraLotm.id("textures/entity/fallen_nighthawk_hat.png"), GRASS = ResourceLocation.withDefaultNamespace("textures/block/short_grass.png");

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (ArtifactFx.CLIENT.isEmpty()) return;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;      // after the clouds, or they shine through the night
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        ArtifactFx.CLIENT.values().removeIf(s -> s.until() < now);
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        CastleScenery.Frame f = new CastleScenery.Frame(cam.x, cam.y, cam.z, new Vector3f(camera.getLeftVector()).negate(), new Vector3f(camera.getUpVector()),
                (now % 72000 + partial) / 20f);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        CastleScenery.fogShader();                                      // vanilla's would cut off all that is fainter than a tenth
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        for (ArtifactFx.Shown s : ArtifactFx.CLIENT.values()) {
            Entity e = mc.level.getEntity(s.entity());
            if (e == null) continue;
            float age = now - s.since() + partial, left = s.until() - now - partial;
            Vec3 at = e.getPosition(partial);
            switch (s.kind()) {
                case EMBLEM -> emblem(f, at, s.size(), Math.min(1, Math.min(age / 12f, left / 12f)));
                case THEFT -> theft(mc, f, e, at.add(0, e.getBbHeight() * 0.62, 0), s, age, partial);
                case STRINGS -> strings(mc, f, e, at, s, partial);
                case GLANCE, HANDS -> {}                                    // MysticalBeings
                case WORN -> {}                                             // WornArtifacts, with the body
                case NIGHT, HEART -> night(mc, f, e, at, s, age, Math.min(1, left / 12f), partial);
            }
        }
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        for (ArtifactFx.Shown s : ArtifactFx.CLIENT.values()) {          // last, so they shine in the dark
            if (s.kind() == ArtifactFx.Kind.HEART && mc.level.getEntity(s.entity()) instanceof LivingEntity e) fallen(mc, event, e, now - s.since() + partial, s.until() - now - partial, partial);
        }
        for (ArtifactFx.Shown s : ArtifactFx.CLIENT.values()) {
            if (s.kind() == ArtifactFx.Kind.HANDS && mc.level.getEntity(s.entity()) instanceof LivingEntity e) MysticalBeings.hands(mc, event.getPoseStack(), cam, e, now - s.since() + partial, s.until() - now - partial, partial);
        }
        if (HELD_SINCE.size() > 64) HELD_SINCE.clear();
    }

    private static void glowing() {
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
    }

    private static float hash(int i, int salt) {
        return CastleScenery.hash(i, salt);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    // ---- the Sun Emblem --------------------------------------------------------------------------------------------------------
    private static void emblem(CastleScenery.Frame f, Vec3 at, float radius, float strength) {
        if (strength <= 0) return;
        RenderSystem.setShaderTexture(0, PUFF);
        glowing();
        BufferBuilder b = CastleScenery.begin();
        band(b, f, at, radius, -1.5f, 3.5f, 1f, 0.78f, 0.28f, 0.16f * strength);
        for (int i = 0; i < 2; i++) {                                  // two waves of it, one after the other
            float t = Mth.frac(f.time() / 3.2f + i * 0.5f);
            band(b, f, at, 0.6f + (radius - 0.6f) * smooth(t), -1.2f, 1.6f, 1f, 0.82f, 0.36f, 0.30f * (1 - t) * Math.min(1, t * 6) * strength);
        }
        for (int i = 0; i < 90; i++) {
            float life = Mth.frac(f.time() * (0.10f + 0.12f * hash(i, 3)) + hash(i, 4)), turn = hash(i, 5) * Mth.TWO_PI + f.time() * 0.05f, r = radius * Mth.sqrt(hash(i, 6));
            float size = 0.07f + 0.11f * hash(i, 7);
            CastleScenery.sprite(b, f, at.x + Mth.cos(turn) * r, at.y - 0.8 + life * 4.5, at.z + Mth.sin(turn) * r, size, size, 0, 1f, 0.83f, 0.42f, 0.9f * Mth.sin(life * Mth.PI) * strength);
        }
        float near = Mth.clamp((f.distance(at.x, at.y + 1.1, at.z) - 1.2f) / 2f, 0, 1);      // not into its bearer's own eyes
        if (near > 0) {
            float beat = 0.9f + 0.1f * Mth.sin(f.time() * 2.2f);
            CastleScenery.sprite(b, f, at.x, at.y + 1.1, at.z, 4.2f * beat, 4.2f * beat, 0, 1f, 0.75f, 0.25f, 0.45f * strength * near);
            for (int i = 0; i < 10; i++) {
                float turn = i * Mth.TWO_PI / 10 + f.time() * 0.22f, up = 0.9f + 0.7f * Mth.sin(i * 2.4f + f.time() * 0.5f), far = 3.6f + 1.1f * (i % 2);
                Vec3 from = at.add(0, 1.1, 0);
                ribbon(b, f, new Vec3[]{from, from.add(Mth.cos(turn) * far, up, Mth.sin(turn) * far)}, 0.5f, 1f, 0.82f, 0.4f, 0.4f * strength * near, 0);
            }
        }
        CastleScenery.end(b);
    }

    /** An upright ring of light, brightest at its foot. */
    private static void band(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float r, float low, float high, float red, float green, float blue, float alpha) {
        int n = 64;
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
            double x0 = at.x + Mth.cos(a0) * r, z0 = at.z + Mth.sin(a0) * r, x1 = at.x + Mth.cos(a1) * r, z1 = at.z + Mth.sin(a1) * r, foot = at.y + Math.min(0, low) * 0.2;
            float s0 = alpha * facing(f, x0 - at.x, z0 - at.z, x0, z0, r), s1 = alpha * facing(f, x1 - at.x, z1 - at.z, x1, z1, r);
            vertex(b, f, x0, at.y + low, z0, 0.5f, 0.5f, red, green, blue, 0);
            vertex(b, f, x1, at.y + low, z1, 0.5f, 0.5f, red, green, blue, 0);
            vertex(b, f, x1, foot, z1, 0.5f, 0.5f, red, green, blue, s1);
            vertex(b, f, x0, foot, z0, 0.5f, 0.5f, red, green, blue, s0);
            vertex(b, f, x0, foot, z0, 0.5f, 0.5f, red, green, blue, s0);
            vertex(b, f, x1, foot, z1, 0.5f, 0.5f, red, green, blue, s1);
            vertex(b, f, x1, at.y + high, z1, 0.5f, 0.5f, red, green, blue, 0);
            vertex(b, f, x0, at.y + high, z0, 0.5f, 0.5f, red, green, blue, 0);
        }
    }

    /** How much of a ring's side turns to the viewer here, so that it has no hard edges where it turns away. */
    private static float facing(CastleScenery.Frame f, double nx, double nz, double x, double z, float r) {
        double dx = x - f.x(), dz = z - f.z(), far = Math.sqrt(dx * dx + dz * dz);
        return far < 1e-4 ? 1 : smooth((float) (Math.abs(dx * nx + dz * nz) / (far * r)) / 0.7f);
    }

    // ---- the Blood Vessel Thief --------------------------------------------------------------------------------------------------
    private static void theft(Minecraft mc, CastleScenery.Frame f, Entity thief, Vec3 from, ArtifactFx.Shown s, float age, float partial) {
        Entity victim = s.others().isEmpty() ? null : mc.level.getEntity(s.others().getFirst());
        if (victim == null) return;
        Vec3 look = thief.getViewVector(partial);
        ArtifactFx.Shown worn = ArtifactFx.CLIENT.get(ArtifactFx.Kind.WORN + ":" + thief.getId());
        double side = worn != null && worn.size() > 0.5f ? -0.35 : 0.35;                  // out of the arm it has grown into
        Vec3 hand = from.add(look.scale(0.5)).add(-look.z * side, -0.1, look.x * side), to = victim.getPosition(partial).add(0, victim.getBbHeight() * 0.6, 0);
        float reach = smooth(age / 7f), fade = 1 - smooth((age - 24) / 8f);
        RenderSystem.setShaderTexture(0, PUFF);
        RenderSystem.defaultBlendFunc();
        BufferBuilder b = CastleScenery.begin();
        Vec3[][] paths = new Vec3[5][];
        for (int i = 0; i < paths.length; i++) {
            int n = 18;
            Vec3[] path = new Vec3[n + 1];
            for (int k = 0; k <= n; k++) {
                float t = k / (float) n * reach, loose = Mth.sin(t * Mth.PI);
                Vec3 p = hand.lerp(to, t);
                path[k] = p.add(loose * (0.75f * Mth.sin(t * 7 + i * 1.9f + age * 0.16f)), loose * (0.6f * Mth.cos(t * 6 + i * 2.7f - age * 0.13f) + 0.35f), loose * (0.75f * Mth.cos(t * 8 + i + age * 0.11f)));
            }
            paths[i] = path;
            ribbon(b, f, path, 0.20f - 0.02f * i, 0.30f, 0.02f, 0.05f, 0.95f * fade, 0.9f * fade);
        }
        CastleScenery.end(b);
        glowing();
        b = CastleScenery.begin();
        for (int i = 0; i < paths.length; i++) {
            ribbon(b, f, paths[i], 0.08f, 0.85f, 0.10f, 0.14f, 0.7f * fade, 0.7f * fade);
            for (int k = 0; k < 4; k++) {                               // what is being drunk, on its way
                float t = Math.min(0.999f, 1 - Mth.frac(age / 16f + k * 0.25f + i * 0.13f));
                Vec3 p = paths[i][(int) (t * 18)].lerp(paths[i][(int) (t * 18) + 1], Mth.frac(t * 18));
                CastleScenery.sprite(b, f, p.x, p.y, p.z, 0.34f, 0.34f, 0, 1f, 0.25f, 0.25f, reach * fade);
            }
        }
        CastleScenery.sprite(b, f, to.x, to.y, to.z, 2.2f, 2.2f, age * 0.1f, 0.9f, 0.08f, 0.12f, 0.55f * reach * fade);
        CastleScenery.end(b);
    }

    // ---- the Antigonus Puppet ------------------------------------------------------------------------------------------------------
    /** Dark red threads: from the puppet to whoever it has, round their limbs, and up from them to a hand nobody sees. */
    private static void strings(Minecraft mc, CastleScenery.Frame f, Entity source, Vec3 at, ArtifactFx.Shown s, float partial) {
        long now = mc.level.getGameTime();
        List<Vec3[]> threads = new ArrayList<>(), up = new ArrayList<>();
        List<Float> widths = new ArrayList<>();
        for (int id : s.others()) {
            Entity t = mc.level.getEntity(id);
            if (t == null) continue;
            long[] held = HELD_SINCE.computeIfAbsent(id, k -> new long[]{now, now});
            if (now - held[1] > 45) held[0] = now;
            held[1] = now;
            float time = now - held[0] + partial, wide = t.getBbWidth(), high = t.getBbHeight();
            Vec3 foot = t.getPosition(partial);
            boolean self = t == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            if (!self) wrap(threads, widths, f, foot, wide, high, id, smooth(time / 100f), 4);
            float yaw = (t instanceof LivingEntity l ? Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : t.getYRot()) * Mth.DEG_TO_RAD, c = Mth.cos(yaw), n = Mth.sin(yaw);
            float[][] joints = {{0.62f, 0.62f, 0}, {-0.62f, 0.62f, 0}, {0.22f, 0.28f, 0}, {-0.22f, 0.28f, 0}, {0, 1.02f, 0}};       // wrists, knees, crown
            if (mc.getEntityRenderDispatcher().getRenderer(t) instanceof LivingEntityRenderer<?, ?> r && r.getModel() instanceof HumanoidModel<?>) {
                int beat = Mth.floor((t.tickCount + partial + id * 7) / 9);             // as PuppetPoseMixin lifts their arms
                for (int i = 0; i < 2; i++) {
                    float x = i == beat % 2 ? 0.35f : 1.57f, z = beat % 4 < 2 == (i == 0) ? 0.30f : 0.75f, along = Mth.cos(x) * 10;      // ten pixels from shoulder to hand
                    joints[i] = new float[]{(i == 0 ? 1 : -1) * (5 + Mth.sin(z) * along) / 10.2f, (22 - Mth.cos(z) * along) / 30.7f, Mth.sin(x) * 10 / 10.2f};
                }
            }
            for (int i = 0; i < joints.length; i++) {
                if (self) break;
                Vec3 joint = joint(foot, joints[i], c, n, wide, high);
                float tall = 5.5f * smooth((time - 10 * i) / 50f), jerk = 0.03f * Mth.sin(Mth.floor(f.time() * 2.2f + i) * 2.7f);
                if (tall > 0.1f) up.add(new Vec3[]{joint, joint.add(jerk, tall * 0.5, jerk), joint.add(c * joints[i][0] * 0.3 * wide, tall, n * joints[i][0] * 0.3 * wide)});
            }
            if (t == source) continue;
            boolean doll = !(source instanceof LivingEntity);
            Vec3 look = source.getViewVector(partial), from = doll ? at.add(0, 0.42, 0) : at.add(look.scale(0.5)).add(-look.z * 0.35, source.getBbHeight() * 0.52, look.x * 0.35);
            for (int i = 0; i < 4; i++) {
                Vec3 to = i < 2 ? joint(foot, joints[i], c, n, wide, high) : foot.add(0, high * (i == 2 ? 0.8 : 0.4), 0);
                int parts = 14;
                Vec3[] path = new Vec3[parts + 1];
                float reach = smooth((time - i * 2) / 10f), slack = 0.5f * (1 - smooth(time / 160f)) + 0.04f;          // and they draw tight
                for (int k = 0; k <= parts; k++) {
                    float u = k / (float) parts * reach, loose = Mth.sin(u * Mth.PI) * slack;
                    path[k] = from.lerp(to, u).add(loose * Mth.sin(u * 6 + i * 2.1f + f.time() * 1.4f), -loose * (0.3f + 0.4f * i), loose * Mth.cos(u * 5 + i * 1.7f + f.time()));
                }
                threads.add(path);
                widths.add(0.034f);
            }
        }
        RenderSystem.setShaderTexture(0, PUFF);
        RenderSystem.defaultBlendFunc();
        BufferBuilder b = CastleScenery.begin();
        for (int i = 0; i < threads.size(); i++) ribbon(b, f, threads.get(i), Math.min(0.05f, widths.get(i)) * 1.9f, 0.16f, 0.005f, 0.015f, 1, 1);
        for (Vec3[] path : up) ribbon(b, f, path, 0.05f, 0.16f, 0.005f, 0.015f, 1, 0);
        CastleScenery.end(b);
        glowing();
        b = CastleScenery.begin();
        for (int i = 0; i < threads.size(); i++) ribbon(b, f, threads.get(i), Math.min(0.05f, widths.get(i)) * 0.8f, 0.75f, 0.05f, 0.08f, 0.75f, 0.75f);
        for (Vec3[] path : up) ribbon(b, f, path, 0.022f, 0.75f, 0.05f, 0.08f, 0.7f, 0);
        CastleScenery.end(b);
    }

    /** A joint to the left of the body's middle, above its feet, and before it, all as shares of its size. */
    private static Vec3 joint(Vec3 foot, float[] at, float c, float n, float wide, float high) {
        return foot.add((c * at[0] - n * at[2]) * wide, at[1] * high, (n * at[0] + c * at[2]) * wide);
    }

    // ---- the night ------------------------------------------------------------------------------------------------------------
    /** Whom the threads hold: since when, and when last. */
    private static final Map<Integer, long[]> HELD_SINCE = new HashMap<>();

    private static void night(Minecraft mc, CastleScenery.Frame f, Entity holder, Vec3 at, ArtifactFx.Shown s, float age, float strength, float partial) {
        if (strength <= 0) return;
        boolean heart = s.kind() == ArtifactFx.Kind.HEART;
        float radius = s.size() * smooth(age / (heart ? 40f : 24f)) * (0.6f + 0.4f * strength);
        if (heart) grass(mc, f, holder, age, strength);
        RenderSystem.setShaderTexture(0, PUFF);

        // the dark
        RenderSystem.defaultBlendFunc();
        BufferBuilder b = CastleScenery.begin();
        shell(b, f, at, radius, 0.80f * strength);
        shell(b, f, at, radius * 0.82f, 0.45f * strength);
        shell(b, f, at, radius * 0.62f, 0.25f * strength);
        CastleScenery.end(b);
        float inside = 1 - Mth.clamp((f.distance(at.x, at.y, at.z) - radius * 0.8f) / (radius * 0.2f + 0.01f), 0, 1);
        if (inside > 0) {
            RenderSystem.disableDepthTest();
            b = CastleScenery.begin();
            shell(b, f, new Vec3(f.x(), f.y(), f.z()), 0.8f, 0.42f * inside * strength);
            CastleScenery.end(b);
            RenderSystem.enableDepthTest();
        }

        // its threads
        long now = mc.level.getGameTime();
        List<Vec3[]> threads = new ArrayList<>();
        List<Float> widths = new ArrayList<>();
        for (int id : s.others()) {
            Entity t = mc.level.getEntity(id);
            if (t == null) continue;
            long[] held = HELD_SINCE.computeIfAbsent(id, k -> new long[]{now, now});
            if (now - held[1] > 45) held[0] = now;                        // let go in between
            held[1] = now;
            float time = now - held[0] + partial;
            wrap(threads, widths, f, t.getPosition(partial), t.getBbWidth(), t.getBbHeight(), id, smooth(time / 14f), heart ? 9 : 12);
            Vec3 hand = at.add(0, holder.getBbHeight() * 0.55, 0), to = t.getPosition(partial).add(0, t.getBbHeight() * 0.55, 0);
            for (int i = 0; i < 2; i++) {
                int n = 12;
                Vec3[] path = new Vec3[n + 1];
                float reach = smooth(time / 8f);
                for (int k = 0; k <= n; k++) {
                    float u = k / (float) n * reach, loose = Mth.sin(u * Mth.PI);
                    path[k] = hand.lerp(to, u).add(loose * 0.4f * Mth.sin(u * 6 + i * 3 + f.time()), -loose * (0.5f + 0.5f * i), loose * 0.4f * Mth.cos(u * 5 + i * 2 + f.time() * 1.3f));
                }
                threads.add(path);
                widths.add(0.05f);
            }
        }
        for (int i = 0; i < (heart ? 46 : 26); i++) {                    // and those that hold nobody yet, waving out of the ground
            float turn = hash(i, 21) * Mth.TWO_PI, r = 2.5f + (Math.min(radius, 20) - 2.5f) * hash(i, 22), tall = (1.2f + 2.4f * hash(i, 23)) * smooth((age - i * 0.6f) / 18f);
            if (tall < 0.05f || radius < 3) continue;
            Vec3 foot = at.add(Mth.cos(turn) * r, -0.6, Mth.sin(turn) * r);
            int n = 9;
            Vec3[] path = new Vec3[n + 1];
            for (int k = 0; k <= n; k++) {
                float u = k / (float) n, sway = u * u * 0.7f;
                path[k] = foot.add(sway * Mth.sin(f.time() * 1.1f + i + u * 3), u * (tall + 0.6f), sway * Mth.cos(f.time() * 0.9f + i * 1.7f + u * 3));
            }
            threads.add(path);
            widths.add(0.07f);
        }
        b = CastleScenery.begin();
        for (int i = 0; i < threads.size(); i++) ribbon(b, f, threads.get(i), widths.get(i) * 1.9f, 0.01f, 0.008f, 0.02f, strength, 0.9f * strength);
        CastleScenery.end(b);

        glowing();
        b = CastleScenery.begin();
        for (int i = 0; i < threads.size(); i++) ribbon(b, f, threads.get(i), widths.get(i) * 0.7f, 0.22f, 0.20f, 0.52f, 0.65f * strength, 0.3f * strength);
        // stars in it, and the ashes shining in the box
        for (int i = 0; i < 130; i++) {
            float turn = hash(i, 31) * Mth.TWO_PI, up = 0.12f + 0.86f * hash(i, 32), flat = Mth.sqrt(1 - up * up), far = radius * 0.8f;
            float size = (0.10f + 0.16f * hash(i, 33)) * radius / 16, shine = 0.6f + 0.4f * Mth.sin(f.time() * (0.8f + hash(i, 34)) + i);
            CastleScenery.sprite(b, f, at.x + Mth.cos(turn) * flat * far, at.y + up * far, at.z + Mth.sin(turn) * flat * far, size, size, 0, 0.78f, 0.84f, 1f, shine * strength);
        }
        for (int i = 0; i < 34; i++) {
            float life = Mth.frac(f.time() * (0.16f + 0.14f * hash(i, 41)) + hash(i, 42)), turn = i * 2.4f + f.time() * 0.4f, r = 0.25f + life * 1.6f;
            CastleScenery.sprite(b, f, at.x + Mth.cos(turn) * r, at.y + 0.9 + life * 2.2, at.z + Mth.sin(turn) * r, 0.08f, 0.08f, 0, 0.72f, 0.82f, 1f, Mth.sin(life * Mth.PI) * strength);
        }
        if (heart) {
            Vec3 moon = at.add(radius * 0.28, radius * 0.58, radius * 0.38);
            float size = radius * 0.16f * smooth((age - 12) / 30f);
            if (size > 0.05f) {
                ring(b, f, moon, 0, size * 3.2f, 0.75f, 0.05f, 0.09f, 0.42f * strength, 0);
                ring(b, f, moon, 0, size * 0.96f, 0.95f, 0.16f, 0.17f, 0.95f * strength, 0.72f * strength);
                ring(b, f, moon, size * 0.96f, size, 0.95f, 0.16f, 0.17f, 0.72f * strength, 0);
            }
            for (int i = 0; i < 70; i++) {
                float life = Mth.frac(f.time() * (0.07f + 0.08f * hash(i, 51)) + hash(i, 52)), turn = hash(i, 53) * Mth.TWO_PI, r = 13 * Mth.sqrt(hash(i, 54));
                CastleScenery.sprite(b, f, at.x + Mth.cos(turn) * r, at.y + 0.2 + life * 3.5, at.z + Mth.sin(turn) * r, 0.13f, 0.13f, 0, 0.35f, 0.6f, 1f, 0.9f * Mth.sin(life * Mth.PI) * strength * smooth(age / 40f));
            }
        }
        CastleScenery.end(b);
    }

    /** A flat ring that faces the viewer, its light running from one strength at the inner edge to another at the outer one. */
    private static void ring(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float in, float out, float red, float green, float blue, float alpha0, float alpha1) {
        int n = 40;
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
            for (int k = 0; k < 4; k++) {
                float a = k == 0 || k == 3 ? a0 : a1, r = k < 2 ? in : out, x = Mth.cos(a) * r, y = Mth.sin(a) * r;
                vertex(b, f, at.x + f.right().x * x + f.up().x * y, at.y + f.right().y * x + f.up().y * y, at.z + f.right().z * x + f.up().z * y, 0.5f, 0.5f,
                        red, green, blue, k < 2 ? alpha0 : alpha1);
            }
        }
    }

    /** A hollow ball of darkness, thin at its rim when seen from outside. */
    private static void shell(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float r, float alpha) {
        if (alpha <= 0.004f || r < 0.05f) return;
        int round = 56, tall = 28;
        for (int i = 0; i < tall; i++) {
            float p0 = -Mth.HALF_PI + Mth.PI * i / tall, p1 = -Mth.HALF_PI + Mth.PI * (i + 1) / tall;
            for (int k = 0; k < round; k++) {
                float a0 = Mth.TWO_PI * k / round, a1 = Mth.TWO_PI * (k + 1) / round;
                point(b, f, at, r, a0, p0, alpha);
                point(b, f, at, r, a1, p0, alpha);
                point(b, f, at, r, a1, p1, alpha);
                point(b, f, at, r, a0, p1, alpha);
            }
        }
    }

    private static void point(BufferBuilder b, CastleScenery.Frame f, Vec3 at, float r, float turn, float up, float alpha) {
        double nx = Mth.cos(up) * Mth.cos(turn), ny = Mth.sin(up), nz = Mth.cos(up) * Mth.sin(turn), x = at.x + nx * r, y = at.y + ny * r, z = at.z + nz * r;
        double dx = x - f.x(), dy = y - f.y(), dz = z - f.z(), far = Math.sqrt(dx * dx + dy * dy + dz * dz);
        float facing = far < 1e-4 ? 1 : (float) (Math.abs(dx * nx + dy * ny + dz * nz) / far);
        vertex(b, f, x, y, z, 0.5f, 0.5f, 0.012f, 0.012f, 0.035f, alpha * smooth(facing / 0.45f));
    }

    /** Threads out of the ground and round a body, up to its neck. */
    private static void wrap(List<Vec3[]> threads, List<Float> widths, CastleScenery.Frame f, Vec3 at, float wide, float high, int id, float grown, int count) {
        for (int i = 0; i < count; i++) {
            float own = hash(id * 31 + i, 11), start = own * Mth.TWO_PI, way = i % 2 == 0 ? 1 : -1, turns = 3.5f + 3f * hash(id + i, 12), top = high * (0.55f + 0.45f * hash(id + i, 13));
            int n = 22;
            Vec3[] path = new Vec3[n + 1];
            for (int k = 0; k <= n; k++) {
                float u = k / (float) n * grown, climb = smooth((u - 0.18f) / 0.82f);
                float r = Mth.lerp(smooth(u * 3.2f), wide * 0.6f + 1.3f + own, wide * 0.62f) + 0.03f * Mth.sin(f.time() * 2 + i);
                float turn = start + way * u * turns + 0.05f * Mth.sin(f.time() * 1.3f + i);
                path[k] = at.add(Mth.cos(turn) * r, -0.1 + climb * top, Mth.sin(turn) * r);
            }
            threads.add(path);
            widths.add(0.055f + 0.03f * own);
        }
    }

    // ---- the blue grass ----------------------------------------------------------------------------------------------------------
    private static List<BlockPos> blades = List.of();
    private static long bladesAt = -1;
    private static int bladesOf;

    private static void grass(Minecraft mc, CastleScenery.Frame f, Entity holder, float age, float strength) {
        long now = mc.level.getGameTime();
        if (bladesOf != holder.getId() || now < bladesAt || now - bladesAt >= 10) {
            bladesOf = holder.getId();
            bladesAt = now;
            List<BlockPos> found = new ArrayList<>();
            BlockPos at = holder.blockPosition();
            for (int dx = -13; dx <= 13; dx++) {
                for (int dz = -13; dz <= 13; dz++) {
                    if (dx * dx + dz * dz > 13 * 13) continue;
                    for (int dy = 3; dy >= -5; dy--) {
                        BlockPos ground = at.offset(dx, dy - 1, dz), over = ground.above();
                        if (!mc.level.getBlockState(ground).isFaceSturdy(mc.level, ground, Direction.UP) || mc.level.getBlockState(over).isCollisionShapeFullBlock(mc.level, over)) continue;
                        found.add(over);
                        break;
                    }
                }
            }
            blades = found;
        }
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, GRASS);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        BufferBuilder b = CastleScenery.begin();
        Vec3 middle = holder.position();
        for (BlockPos p : blades) {
            int seed = p.getX() * 73 + p.getZ() * 179;
            float far = (float) Math.sqrt(p.distToCenterSqr(middle.x, p.getY() + 0.5, middle.z)), grown = smooth((age - far * 2.2f) / 14f) * strength;
            if (grown < 0.03f || hash(seed, 61) > 0.93f) continue;
            float high = (0.55f + 0.5f * hash(seed, 62)) * grown, edge = 1 - 0.55f * smooth((far - 8) / 5f), pulse = 0.88f + 0.12f * Mth.sin(f.time() * 1.6f - far * 0.6f);
            double x = p.getX() + 0.5 + 0.3 * (hash(seed, 63) - 0.5), z = p.getZ() + 0.5 + 0.3 * (hash(seed, 64) - 0.5), y = p.getY() - 0.01;
            float bend = 0.10f * Mth.sin(f.time() * 1.4f + seed), turn = 0.6f + hash(seed, 65), c = Mth.cos(turn) * 0.5f, s = Mth.sin(turn) * 0.5f;
            for (int q = 0; q < 2; q++) {
                float ox = q == 0 ? c : -s, oz = q == 0 ? s : c;
                vertex(b, f, x - ox, y, z - oz, 0, 1, 0.10f, 0.20f, 0.55f, edge);
                vertex(b, f, x + ox, y, z + oz, 1, 1, 0.10f, 0.20f, 0.55f, edge);
                vertex(b, f, x + ox + bend, y + high, z + oz + bend, 1, 0, 0.42f * pulse, 0.74f * pulse, pulse, edge);
                vertex(b, f, x - ox + bend, y + high, z - oz + bend, 0, 0, 0.42f * pulse, 0.74f * pulse, pulse, edge);
            }
        }
        CastleScenery.end(b);
        RenderSystem.depthMask(false);
        CastleScenery.fogShader();
    }

    // ---- the fallen ------------------------------------------------------------------------------------------------------------
    private static ModelPart body, hat;

    private static void models(Minecraft mc) {
        if (body != null) return;
        body = mc.getEntityModels().bakeLayer(ModelLayers.PLAYER);
        body.getChild("ear").visible = false;
        body.getChild("cloak").visible = false;
        MeshDefinition mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("brim", CubeListBuilder.create().texOffs(0, 0).addBox(-6, -8.2f, -6, 12, 1, 12), PartPose.ZERO);
        mesh.getRoot().addOrReplaceChild("crown", CubeListBuilder.create().texOffs(0, 16).addBox(-4.5f, -13.2f, -4.5f, 9, 5, 9), PartPose.ZERO);
        hat = LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    /** Five of them, shoulder to shoulder behind whoever gave their heart; one after the other lifts an arm. */
    private static void fallen(Minecraft mc, RenderLevelStageEvent event, LivingEntity holder, float age, float left, float partial) {
        models(mc);
        var buffers = mc.renderBuffers().bufferSource();
        Vec3 cam = event.getCamera().getPosition(), at = holder.getPosition(partial);
        float yaw = Mth.rotLerp(partial, holder.yBodyRotO, holder.yBodyRot), time = mc.level.getGameTime() % 72000 + partial;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));                        // -Z is where the holder looks
        for (int i = 0; i < 5; i++) {
            float here = smooth((age - 16 - i * 6) / 22f) * Math.min(1, left / 14f), side = i - 2;
            if (here <= 0.01f) continue;
            pose.pushPose();
            pose.translate(side * 1.5f, 0.08f + 0.05f * Mth.sin(time * 0.06f + i * 1.8f) - 0.5f * (1 - here), 2.1f + 0.35f * side * side * 0.5f);
            pose.mulPose(Axis.YP.rotationDegrees(-side * 4));
            pose.scale(-0.9375f, -0.9375f, 0.9375f);
            pose.translate(0, -1.501f, 0);
            float lift = smooth(Mth.sin(time * 0.05f - i * 1.3f) * 1.6f - 0.4f), breath = Mth.sin(time * 0.07f + i);
            pose(i, lift, breath);
            int color = ((int) (here * 190) << 24) | 0xc8dcff;
            body.render(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(GHOST)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
            hat.copyFrom(body.getChild("head"));
            hat.render(pose, buffers.getBuffer(RenderType.entityTranslucentEmissive(HAT)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
            pose.popPose();
        }
        pose.popPose();
        buffers.endBatch();
    }

    private static void pose(int i, float lift, float breath) {
        turn("head", 0.05f * breath, 0.12f * Mth.sin(i * 2.3f), 0);
        turn("hat", 0.05f * breath, 0.12f * Mth.sin(i * 2.3f), 0);
        for (String arm : new String[]{"right_arm", "right_sleeve"}) turn(arm, -1.5f * lift, -0.1f * lift, 0.06f + 0.02f * breath);
        for (String arm : new String[]{"left_arm", "left_sleeve"}) turn(arm, 0.05f * breath, 0, -0.06f - 0.02f * breath);
        for (String leg : new String[]{"right_leg", "right_pants", "left_leg", "left_pants", "body", "jacket"}) turn(leg, 0, 0, 0);
    }

    private static void turn(String part, float x, float y, float z) {
        body.getChild(part).setRotation(x, y, z);
    }

    // ---- shapes ------------------------------------------------------------------------------------------------------------------
    /** A soft band along these points that always shows the viewer its face. */
    private static void ribbon(BufferBuilder b, CastleScenery.Frame f, Vec3[] path, float width, float red, float green, float blue, float alpha0, float alpha1) {
        int n = path.length - 1;
        Vec3 eye = new Vec3(f.x(), f.y(), f.z()), before = null;
        for (int i = 0; i <= n; i++) {
            Vec3 along = path[Math.min(n, i + 1)].subtract(path[Math.max(0, i - 1)]), side = along.cross(eye.subtract(path[i]));
            side = side.lengthSqr() < 1e-9 ? before == null ? new Vec3(0, width / 2, 0) : before : side.normalize().scale(width / 2);
            if (before != null) {
                float a0 = Mth.lerp((i - 1) / (float) n, alpha0, alpha1), a1 = Mth.lerp(i / (float) n, alpha0, alpha1);
                Vec3 p = path[i - 1], q = path[i];
                vertex(b, f, p.x - before.x, p.y - before.y, p.z - before.z, 0, 0.5f, red, green, blue, a0);
                vertex(b, f, p.x + before.x, p.y + before.y, p.z + before.z, 1, 0.5f, red, green, blue, a0);
                vertex(b, f, q.x + side.x, q.y + side.y, q.z + side.z, 1, 0.5f, red, green, blue, a1);
                vertex(b, f, q.x - side.x, q.y - side.y, q.z - side.z, 0, 0.5f, red, green, blue, a1);
            }
            before = side;
        }
    }

    private static void vertex(BufferBuilder b, CastleScenery.Frame f, double x, double y, double z, float u, float v, float red, float green, float blue, float alpha) {
        b.addVertex((float) (x - f.x()), (float) (y - f.y()), (float) (z - f.z())).setUv(u, v)
                .setColor(Mth.clamp(red, 0f, 1f), Mth.clamp(green, 0f, 1f), Mth.clamp(blue, 0f, 1f), Mth.clamp(alpha, 0f, 1f));
    }
}
