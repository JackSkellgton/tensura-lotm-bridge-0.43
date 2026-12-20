package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.artifact.ArtifactItems;
import com.mcslop.tensuralotm.artifact.ArtifactNet;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Arrodes afloat: the silver mirror hovers at her holder's shoulder and drifts after them, bobbing, tilting into her own
 * movement and now and then turning once about to show her patterned back. A ring of pale light turns behind her: faint
 * while she idles, brighter while she listens (the glyphs of an enchantment stream into her), and flaring as she speaks.
 * Drawn on the clients only; the server just says who she floats beside (artifact/ArrodesCompanion).
 */
public final class ArrodesRender {
    private ArrodesRender() {}

    private static final Map<Integer, Mirror> MIRRORS = new HashMap<>();
    private static final int TURN_EVERY = 300, TURN_TICKS = 34;

    private static final class Mirror {
        double x, y, z, ox, oy, oz;
        float yaw, oYaw, roll, oRoll, pitch, oPitch, size, oSize, ring, oRing, speak, oSpeak;
        int age;
        boolean placed;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            MIRRORS.clear();
            return;
        }
        if (mc.isPaused()) return;
        for (int id : ArtifactNet.FLOATING.keySet()) {
            if (mc.level.getEntity(id) instanceof Player) MIRRORS.computeIfAbsent(id, k -> new Mirror());
        }
        for (Iterator<Map.Entry<Integer, Mirror>> it = MIRRORS.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            Entity e = mc.level.getEntity(entry.getKey());
            Integer state = ArtifactNet.FLOATING.get(entry.getKey());
            if (!(e instanceof Player p) || state == null && entry.getValue().size <= 0.02f) {
                it.remove();
                continue;
            }
            tick(mc, entry.getValue(), p, state == null ? ArtifactNet.AWAY : state);
        }
    }

    private static void tick(Minecraft mc, Mirror m, Player p, int state) {
        m.ox = m.x;
        m.oy = m.y;
        m.oz = m.z;
        m.oYaw = m.yaw;
        m.oRoll = m.roll;
        m.oPitch = m.pitch;
        m.oSize = m.size;
        m.oRing = m.ring;
        m.oSpeak = m.speak;
        m.age++;

        // Where she wants to be: at the edge of her holder's sight, or beside the shoulder for everyone else
        boolean ownEyes = p == mc.player && mc.options.getCameraType().isFirstPerson();
        float facing = (ownEyes ? p.getYRot() : p.yBodyRot) * Mth.DEG_TO_RAD;
        double ahead = ownEyes ? 1.1 : -0.15, side = ownEyes ? 0.98 : 0.8;
        double fx = -Mth.sin(facing), fz = Mth.cos(facing);
        double bob = Math.sin(m.age * 0.085) * 0.055 + Math.sin(m.age * 0.037) * 0.03;
        double tx = p.getX() + fx * ahead - fz * side;
        double ty = p.getEyeY() + (ownEyes ? 0.02 : 0.12) + bob;
        double tz = p.getZ() + fz * ahead + fx * side;
        Vec3 eyes = p.getEyePosition();
        if (!m.placed || sq(tx - m.x, ty - m.y, tz - m.z) > 144) {
            m.x = m.ox = tx;
            m.y = m.oy = ty;
            m.z = m.oz = tz;
            m.yaw = m.oYaw = facing * Mth.RAD_TO_DEG + 180;
            m.placed = true;
            mc.level.playLocalSound(tx, ty, tz, SoundEvents.AMETHYST_CLUSTER_STEP, SoundSource.PLAYERS, 0.6f, 1.5f, false);
            for (int i = 0; i < (ownEyes ? 0 : 14); i++) {
                mc.level.addParticle(ParticleTypes.END_ROD, tx, ty, tz, rnd(mc) * 0.06, rnd(mc) * 0.06, rnd(mc) * 0.06);
            }
        } else {
            m.x += (tx - m.x) * 0.24;
            m.y += (ty - m.y) * 0.2;
            m.z += (tz - m.z) * 0.24;
        }

        boolean speaking = System.currentTimeMillis() - ArtifactNet.SPOKE.getOrDefault(p.getId(), 0L) < 2600;
        m.size += ((state == ArtifactNet.AWAY ? 0f : 1f) - m.size) * 0.22f;
        m.ring += ((speaking ? 1f : state == ArtifactNet.LISTENING ? 0.6f : 0.22f) - m.ring) * 0.12f;
        m.speak += ((speaking ? 1f : 0f) - m.speak) * 0.25f;

        // She looks at her holder; when no one is asking her anything her gaze wanders
        float want = (float) (Mth.atan2(-(eyes.x - m.x), eyes.z - m.z) * Mth.RAD_TO_DEG);
        if (state == ArtifactNet.IDLE && !speaking) want += Mth.sin(m.age * 0.021f) * 26f;
        m.yaw += Mth.wrapDegrees(want - m.yaw) * 0.18f;
        double vx = m.x - m.ox, vz = m.z - m.oz;
        float yr = m.yaw * Mth.DEG_TO_RAD;
        float sideways = (float) (vx * Mth.cos(yr) + vz * Mth.sin(yr)), forward = (float) (-vx * Mth.sin(yr) + vz * Mth.cos(yr));
        m.roll += (Mth.clamp(sideways * 90f, -28f, 28f) + Mth.sin(m.age * 0.05f) * 3.5f - m.roll) * 0.2f;
        m.pitch += (Mth.clamp(forward * 70f, -24f, 24f) + (float) ((m.y - eyes.y) * 14) + (speaking ? Mth.sin(m.age * 0.8f) * 5f : 0) - m.pitch) * 0.25f;

        if (state == ArtifactNet.AWAY) return;
        double px = m.x, pz = m.z;
        if (ownEyes) {                                   // behind her, or they would fill her holder's eye
            px += fx * 1.3 - fz * 0.5;
            pz += fz * 1.3 + fx * 0.5;
        }
        if (state == ArtifactNet.LISTENING && m.age % 4 == 0) {                              // glyphs stream into the glass
            mc.level.addParticle(ParticleTypes.ENCHANT, px, m.y + 0.1, pz, rnd(mc) * 0.9, 0.2 + rnd(mc) * 0.5, rnd(mc) * 0.9);
        }
        if (speaking && m.age % 3 == 0) {
            mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, px + rnd(mc) * 0.4, m.y + rnd(mc) * 0.5, pz + rnd(mc) * 0.4, 0, 0.02, 0);
        }
        if (m.age % 46 == 0) {
            mc.level.addParticle(ParticleTypes.END_ROD, px + rnd(mc) * 0.3, m.y - 0.2, pz + rnd(mc) * 0.3, 0, -0.012, 0);
        }
    }

    private static double sq(double a, double b, double c) {
        return a * a + b * b + c * c;
    }

    private static double rnd(Minecraft mc) {
        return mc.level.random.nextDouble() * 2 - 1;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || MIRRORS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        ItemStack stack = new ItemStack(ArtifactItems.ARRODES.get());
        for (var entry : MIRRORS.entrySet()) {
            Mirror m = entry.getValue();
            Entity holder = mc.level.getEntity(entry.getKey());
            if (!m.placed || holder == null || mc.player != null && holder.isInvisibleTo(mc.player)) continue;
            float t = event.getPartialTick().getGameTimeDeltaPartialTick(!mc.level.tickRateManager().isEntityFrozen(holder));
            double x = Mth.lerp(t, m.ox, m.x), y = Mth.lerp(t, m.oy, m.y), z = Mth.lerp(t, m.oz, m.z);
            float size = Mth.lerp(t, m.oSize, m.size), speak = Mth.lerp(t, m.oSpeak, m.speak), ring = Mth.lerp(t, m.oRing, m.ring);
            float turn = 0;
            int phase = m.age % TURN_EVERY;
            if (phase < TURN_TICKS && m.age > TURN_EVERY && speak < 0.1f) {
                float f = (phase + t) / TURN_TICKS;
                turn = 360f * f * f * (3 - 2 * f);
            }
            pose.pushPose();
            pose.translate(x - cam.x, y - cam.y, z - cam.z);
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(t, m.oYaw, m.yaw) + turn));
            pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(t, m.oPitch, m.pitch)));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(t, m.oRoll, m.roll)));
            pose.scale(size, size, size);
            halo(pose, buffers, ring * size, speak, m.age + t);
            float s = 0.56f + 0.03f * speak * Mth.sin((m.age + t) * 0.6f);
            pose.pushPose();
            pose.scale(s, s, s);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(x, y, z));
            int glow = Mth.clamp((int) (5 + 10 * Math.max(speak, ring - 0.25f)), 0, 15);          // she is never quite dark
            light = LightTexture.pack(Math.max(LightTexture.block(light), glow), LightTexture.sky(light));
            mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, mc.level, 0);
            pose.popPose();
            buffers.endBatch();                              // the mirror first, or the light on her glass would hide it
            sheen(pose, buffers, size, ring, speak, m.age + t, x, z);
            pose.popPose();
        }
        buffers.endBatch();
    }

    /** Light in the silver: a pale depth that wakes as she listens and speaks, and a gleam that slides over the glass now and then. */
    private static void sheen(PoseStack pose, MultiBufferSource buffers, float size, float ring, float speak, float age, double x, double z) {
        if (size < 0.5f) return;
        VertexConsumer v = buffers.getBuffer(RenderType.lightning());
        pose.pushPose();
        pose.translate(0, 0, GLASS_Z);
        Matrix4f mat = pose.last().pose();
        float depth = (0.10f + 0.34f * ring + 0.18f * speak * Mth.sin(age * 0.5f)) * size;
        disc(v, mat, 0f, depth);
        // The gleam also moves with her holder, as a reflection would
        float at = ((age / 110f + (float) (x + z) * 0.25f) % 1f + 1f) % 1f * 3.2f - 1.1f;
        for (float[] stripe : new float[][]{{0f, 0.055f, 0.5f}, {0.085f, 0.018f, 0.35f}}) {
            pose.translate(0, 0, 0.006f);                    // each layer a hair in front of the last, or they flicker
            mat = pose.last().pose();
            float c = (at + stripe[0] * 4) * GLASS_W, h = stripe[1];
            for (int i = 0; i < 10; i++) {
                float y0 = -GLASS_H + i * GLASS_H / 5, y1 = y0 + GLASS_H / 5;
                stripe(v, mat, c + y0 * 0.55f, y0, c + y1 * 0.55f, y1, h, stripe[2] * size * 0.8f);
            }
        }
        pose.popPose();
    }

    private static final float GLASS_W = 0.135f, GLASS_H = 0.165f,GLASS_Z = 0.048f;

    /** One slanted piece of the gleam, kept to the oval of the glass. */
    private static void stripe(VertexConsumer v, Matrix4f mat, float xa, float ya, float xb, float yb, float half, float alpha) {
        float wa = GLASS_W * Mth.sqrt(Math.max(0, 1 - sqr(ya / GLASS_H))), wb = GLASS_W * Mth.sqrt(Math.max(0, 1 - sqr(yb / GLASS_H)));
        float la = Mth.clamp(xa - half, -wa, wa), ra = Mth.clamp(xa + half, -wa, wa), lb = Mth.clamp(xb - half, -wb, wb), rb = Mth.clamp(xb + half, -wb, wb);
        if (ra - la < 1e-4f && rb - lb < 1e-4f) return;
        float ma = Mth.clamp(xa, -wa, wa), mb = Mth.clamp(xb, -wb, wb);
        quad(v, mat, la, ya, 0, ma, ya, alpha, mb, yb, alpha, lb, yb, 0);
        quad(v, mat, ma, ya, alpha, ra, ya, 0, rb, yb, 0, mb, yb, alpha);
    }

    private static float sqr(float f) {
        return f * f;
    }

    /** The glass, lit from the rim inwards or the middle outwards. */
    private static void disc(VertexConsumer v, Matrix4f mat, float rim, float middle) {
        int n = 24;
        for (int i = 0; i < n; i++) {
            float b = i * Mth.TWO_PI / n, c = (i + 1) * Mth.TWO_PI / n;
            quad(v, mat, 0, 0, middle, Mth.cos(b) * GLASS_W, Mth.sin(b) * GLASS_H, rim, Mth.cos(c) * GLASS_W, Mth.sin(c) * GLASS_H, rim, 0, 0, middle);
        }
    }

    /** The ring behind her: a soft band, twelve marks turning along it and, as she speaks, a ripple running outwards. */
    private static void halo(PoseStack pose, MultiBufferSource buffers, float light, float speak, float age) {
        if (light <= 0.01f) return;
        VertexConsumer v = buffers.getBuffer(RenderType.lightning());
        pose.pushPose();
        pose.translate(0, 0, -0.07f);
        Matrix4f mat = pose.last().pose();
        float breathe = 0.85f + 0.15f * Mth.sin(age * 0.11f);
        band(v, mat, 0.30f, 0.345f, 0f, 0.62f * light * breathe);
        band(v, mat, 0.345f, 0.43f, 0.5f * light * breathe, 0f);
        pose.mulPose(Axis.ZP.rotationDegrees(age * (0.9f + 1.6f * speak)));
        Matrix4f turning = pose.last().pose();
        for (int i = 0; i < 12; i++) {
            float a = i * Mth.TWO_PI / 12, len = i % 3 == 0 ? 0.085f : 0.045f;
            mark(v, turning, a, 0.375f, 0.375f + len, 0.011f, 0.9f * light);
        }
        pose.popPose();
        if (speak > 0.05f) {
            float f = (age * 0.045f) % 1f, r = 0.36f + 0.34f * f, a = speak * (1 - f) * 0.5f;
            pose.pushPose();
            pose.translate(0, 0, -0.06f);
            band(v, pose.last().pose(), r, r + 0.03f, a, 0f);
            pose.popPose();
        }
    }

    private static void band(VertexConsumer v, Matrix4f mat, float r0, float r1, float a0, float a1) {
        int n = 36;
        for (int i = 0; i < n; i++) {
            float b = i * Mth.TWO_PI / n, c = (i + 1) * Mth.TWO_PI / n;
            quad(v, mat, Mth.cos(b) * r0, Mth.sin(b) * r0 * 1.25f, a0, Mth.cos(b) * r1, Mth.sin(b) * r1 * 1.25f, a1,
                    Mth.cos(c) * r1, Mth.sin(c) * r1 * 1.25f, a1, Mth.cos(c) * r0, Mth.sin(c) * r0 * 1.25f, a0);
        }
    }

    private static void mark(VertexConsumer v, Matrix4f mat, float angle, float r0, float r1, float half, float alpha) {
        float c = Mth.cos(angle), s = Mth.sin(angle), px = -s * half, py = c * half;
        quad(v, mat, c * r0 + px, s * r0 + py, alpha, c * r1, s * r1, 0f, c * r1, s * r1, 0f, c * r0 - px, s * r0 - py, alpha);
    }

    /** Both sides of a quad, in her pale moonlight blue. */
    private static void quad(VertexConsumer v, Matrix4f m, float x0, float y0, float a0, float x1, float y1, float a1,
                             float x2, float y2, float a2, float x3, float y3, float a3) {
        point(v, m, x0, y0, a0);
        point(v, m, x1, y1, a1);
        point(v, m, x2, y2, a2);
        point(v, m, x3, y3, a3);
        point(v, m, x3, y3, a3);
        point(v, m, x2, y2, a2);
        point(v, m, x1, y1, a1);
        point(v, m, x0, y0, a0);
    }

    private static void point(VertexConsumer v, Matrix4f m, float x, float y, float a) {
        v.addVertex(m, x, y, 0).setColor(0.66f, 0.80f, 1f, Mth.clamp(a, 0f, 1f));
    }
}
