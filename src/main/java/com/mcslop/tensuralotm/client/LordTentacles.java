package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The tentacles of the Lord of Mysteries. Each one is bent, not moved: from its root a frame walks along the tentacle and
 * is turned a little at every step, so it keeps its length, rolls up at the tip and lets a bend travel from root to tip,
 * the way an octopus moves its arms. On top of that they feel the world: they stream behind a running Lord, lag when the
 * Lord turns, fly up in a fall, lie down on the ground, strike along when the Lord strikes and clench when it hurts.
 *
 * Four great ones rise behind the shoulders, six flow from under the cloak over the ground, and one winds around each
 * wrist. Drawn in three passes: the skin (swirls on the back, suckers below), the wet shine (by the angle to the viewer)
 * and a faint light that runs along the engraved swirls.
 *
 * Space: the body part's (blocks, Y down, -Z ahead, the right hand at -X).
 */
final class LordTentacles {
    private static final ResourceLocation SKIN = TensuraLotm.id("textures/entity/lord_tentacle.png");
    private static final ResourceLocation GLOSS = TensuraLotm.id("textures/entity/lord_tentacle_gloss.png");
    private static final ResourceLocation RUNES = TensuraLotm.id("textures/entity/lord_tentacle_runes.png");
    /** The skin takes this part of its texture's width; the rest holds the sucker. */
    private static final float SKIN_U = 0.75f;
    private static final float FLOOR = 1.49f;
    private static final float TAU = (float) (Math.PI * 2);

    /**
     * @param dir    where it sets out to; {@code under} is the side with the suckers, {@code turnN} bends towards it
     * @param turnN  bend towards the suckers at s = 0, 0.25, 0.5, 0.75, 1, in radians per whole length; turnB sideways
     * @param curl   how tightly the tip rolls up (radians per whole length at the very tip; the sign is the direction)
     */
    private record Shape(float[] base, float[] dir, float[] under, float length, float radius, float[] turnN, float[] turnB,
                         float curl, float curlSide, float phase, boolean great, int side) {}

    private static final Shape[] SHAPES = {
            // the great ones, behind the shoulders: out, up, then over with a rolled tip
            great(-1, 0.17f, 0.40f, 0.20f, 0.80f, 0.60f, 2.35f, 0.150f, new float[]{5.0f, 5.2f, -2.6f, 0.5f, 4.0f}, 0.4f, 25f, 0.0f),
            great(1, 0.17f, 0.40f, 0.20f, 0.85f, 0.52f, 2.15f, 0.142f, new float[]{5.4f, 4.8f, -3.2f, 1.0f, 5.0f}, -0.3f, 27f, 2.4f),
            great(-1, 0.21f, 0.62f, 0.17f, 1.00f, 0.22f, 1.85f, 0.122f, new float[]{1.8f, 4.2f, 1.4f, -3.0f, -4.0f}, -0.6f, -24f, 4.1f),
            great(1, 0.21f, 0.62f, 0.17f, 1.00f, 0.28f, 1.95f, 0.126f, new float[]{1.6f, 4.4f, 0.6f, 1.0f, 4.0f}, 0.6f, 22f, 5.7f),
            // those under the cloak: down, then over the ground
            low(-1, 0.16f, 0.64f, 0.02f, -0.60f, 1.80f, 0.112f, 1.1f, 22f, 1.0f),
            low(1, 0.16f, 0.64f, 0.02f, -0.50f, 1.90f, 0.118f, -1.3f, -23f, 2.9f),
            low(-1, 0.20f, 0.66f, 0.14f, 0.25f, 2.00f, 0.124f, -1.4f, 24f, 4.6f),
            low(1, 0.20f, 0.66f, 0.14f, 0.35f, 1.85f, 0.120f, 1.2f, 21f, 0.4f),
            low(-1, 0.10f, 0.66f, 0.22f, 1.30f, 1.85f, 0.116f, 1.6f, -22f, 3.5f),
            low(1, 0.10f, 0.66f, 0.22f, 1.15f, 2.00f, 0.122f, -1.2f, 23f, 5.2f),
    };

    private static Shape great(int side, float x, float y, float z, float out, float back, float length, float radius, float[] turnN,
                               float lean, float curl, float phase) {
        return new Shape(new float[]{side * x, y, z}, new float[]{side * out, 0.25f, back}, new float[]{0, -1, 0}, length, radius,
                turnN, new float[]{lean * side, lean * side, -lean * side, lean * side, 0}, curl, 0, phase, true, side);
    }

    private static Shape low(int side, float x, float y, float z, float back, float length, float radius, float wind, float curl, float phase) {
        return new Shape(new float[]{side * x, y, z}, new float[]{side * 0.55f, 0.95f, back * 0.55f}, new float[]{-side, 0.3f, -back},
                length, radius, new float[]{0.6f, -1.6f, -2.2f, 0f, 0f}, new float[]{0, wind, wind * 1.5f, -wind * 2.5f, 0},
                curl > 0 ? -curl * 0.35f : 0, curl, phase, false, side);
    }

    // ---- what a Lord's tentacles feel ----------------------------------------------------------------------------------

    /** Smoothed motion of one wearer, in the body's space. Also used by the cloak. */
    static final class Motion {
        float age = Float.NaN, clock, dragX, dragY, dragZ, turn, ground = 1, alert, yaw;

        /** A soft step that does not depend on the frame rate. */
        private static float ease(float from, float to, float speed, float dt) {
            return from + (to - from) * (1f - (float) Math.exp(-speed * dt));
        }
    }

    private static final Map<AbstractClientPlayer, Motion> MOTION = new WeakHashMap<>();

    static Motion motion(AbstractClientPlayer p, float pt, float age) {
        Motion m = MOTION.computeIfAbsent(p, x -> new Motion());
        float yaw = Mth.rotLerp(pt, p.yBodyRotO, p.yBodyRot);
        float dt = age - m.age;
        if (Float.isNaN(dt) || dt < 0 || dt > 40) {                        // seen for the first time, or again after a while
            m.age = age;
            m.yaw = yaw;
            m.clock = age;
            return m;
        }
        if (dt < 1.0e-3f) return m;                                        // drawn twice in this frame
        m.age = age;
        // how far the vanilla cape lags behind its wearer says where the air comes from
        double dx = Mth.lerp(pt, p.xCloakO, p.xCloak) - Mth.lerp(pt, p.xo, p.getX());
        double dy = Mth.lerp(pt, p.yCloakO, p.yCloak) - Mth.lerp(pt, p.yo, p.getY());
        double dz = Mth.lerp(pt, p.zCloakO, p.zCloak) - Mth.lerp(pt, p.zo, p.getZ());
        float sin = Mth.sin(yaw * Mth.DEG_TO_RAD), cos = Mth.cos(yaw * Mth.DEG_TO_RAD);
        m.dragX = Motion.ease(m.dragX, Mth.clamp((float) (dx * cos + dz * sin), -1.2f, 1.2f), 0.35f, dt);
        m.dragZ = Motion.ease(m.dragZ, Mth.clamp((float) (dx * sin - dz * cos), -1.2f, 1.2f), 0.35f, dt);
        m.dragY = Motion.ease(m.dragY, Mth.clamp((float) -dy, -1.2f, 1.2f), 0.35f, dt);
        m.turn = Motion.ease(m.turn, Mth.clamp(Mth.wrapDegrees(yaw - m.yaw) / dt, -25f, 25f) / 25f, 0.18f, dt);
        m.yaw = yaw;
        m.ground = Motion.ease(m.ground, p.onGround() ? 1 : 0, 0.25f, dt);
        m.alert = Motion.ease(m.alert, p.swinging || p.hurtTime > 0 || p.isUsingItem() ? 1 : 0, p.swinging || p.hurtTime > 0 ? 0.5f : 0.02f, dt);
        float speed = Math.min(1f, Mth.sqrt(m.dragX * m.dragX + m.dragZ * m.dragZ));
        m.clock += dt * (1f + 0.9f * m.alert + 0.5f * speed);              // livelier in a fight and on the run
        return m;
    }

    // ---- one tentacle --------------------------------------------------------------------------------------------------

    private static final int MAX = 40, AROUND = 12;
    private static final float[] COS = new float[AROUND + 1], SIN = new float[AROUND + 1];
    /** The tentacle being drawn: places, radii, and the frame (along, towards the suckers, sideways). Render thread only. */
    private static final Vector3f[] AT = vectors(), T = vectors(), N = vectors(), B = vectors();
    private static final float[] R = new float[MAX], S = new float[MAX];

    static {
        for (int j = 0; j <= AROUND; j++) {
            COS[j] = Mth.cos(TAU * j / AROUND);
            SIN[j] = Mth.sin(TAU * j / AROUND);
        }
    }

    private static Vector3f[] vectors() {
        Vector3f[] v = new Vector3f[MAX];
        for (int i = 0; i < MAX; i++) v[i] = new Vector3f();
        return v;
    }

    private static float smooth(float from, float to, float x) {
        float t = Mth.clamp((x - from) / (to - from), 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    private static float at(float[] keys, float s) {
        float x = s * (keys.length - 1);
        int i = Math.min((int) x, keys.length - 2);
        float f = x - i;
        return Mth.lerp(f * f * (3 - 2 * f), keys[i], keys[i + 1]);
    }

    private static float bell(float x, float width) {
        return (float) Math.exp(-(x * x) / (width * width));
    }

    /** Turns {@code a} towards {@code b} by {@code angle}; both stay at right angles. */
    private static void turn(Vector3f a, Vector3f b, float angle) {
        float c = Mth.cos(angle), s = Mth.sin(angle);
        float ax = a.x, ay = a.y, az = a.z;
        a.set(ax * c + b.x * s, ay * c + b.y * s, az * c + b.z * s);
        b.set(b.x * c - ax * s, b.y * c - ay * s, b.z * c - az * s);
    }

    /** Makes the frame square again after {@code t} was pushed. */
    private static void square(Vector3f t, Vector3f n, Vector3f b) {
        t.normalize();
        float along = t.dot(n);
        n.sub(t.x * along, t.y * along, t.z * along);
        if (n.lengthSquared() < 1e-6f) n.set(t.y, -t.x, 0.01f);
        n.normalize();
        t.cross(n, b);
    }

    /** The body of a tentacle: thick for long, then running out into a thin tip. It swells and thins as it breathes. */
    private static float girth(float s, float clock, float phase) {
        return (1f - 0.35f * s) * (float) Math.pow(1f - Math.pow(s, 1.7f) * 0.985f, 0.85f) * (1f + 0.06f * Mth.sin(clock * 0.09f + phase * 2f - s * 7f));
    }

    private static void bend(Shape k, Motion m, int n, float strike, float hurt, boolean crouch) {
        float c = m.clock;
        float ph = k.phase();
        // now and then one of them unrolls and reaches: a bend runs from its root to its tip
        float beat = (c + ph * 47f) / (k.great() ? 190f : 250f);
        float reach = (beat - Mth.floor(beat)) * 4f;                        // 0..1 while reaching
        float open = reach < 1.5f ? smooth(0f, 0.6f, reach) * (1 - smooth(0.9f, 1.5f, reach)) : 0f;
        float slow = Mth.sin(c * 0.023f + ph * 1.3f);                       // the tip rolls up and loosens
        float curl = (0.85f + 0.3f * slow) * (1f - 0.85f * open) + 0.5f * hurt + (crouch ? 0.25f : 0f);
        if (k.great()) curl *= 1f - 0.8f * strike;
        float length = k.length() * (crouch ? 0.85f : 1f) * (1f + 0.04f * Mth.sin(c * 0.041f + ph) + 0.12f * open - 0.1f * hurt);
        float lively = 1f + 0.5f * m.alert;
        float floor = Mth.lerp(m.ground, 3.2f, FLOOR);

        Vector3f p = new Vector3f(k.base()), t = new Vector3f(k.dir()).normalize(), u = new Vector3f(k.under()), b = new Vector3f();
        square(t, u, b);
        float s = 0;
        for (int i = 0; i < n; i++) {
            S[i] = s;
            R[i] = k.radius() * girth(s, c, ph);
            AT[i].set(p);
            T[i].set(t);
            N[i].set(u);
            B[i].set(b);
            if (i == n - 1) break;
            float next = (float) Math.pow((i + 1) / (float) (n - 1), 0.9);  // denser towards the tip, where it rolls up
            float ds = next - s, mid = (s + next) / 2f;
            float free = 0.25f + mid;
            float tip = mid * mid * mid;
            float wave = Mth.sin(c * 0.075f + ph - mid * 6.5f), wave2 = Mth.sin(c * 0.052f + ph * 2.1f - mid * 4.4f);
            float kn = at(k.turnN(), mid) + k.curl() * curl * tip
                    + lively * free * (k.great() ? 2.6f : 1.3f) * wave
                    + (k.great() ? 0.9f : 0.3f) * Mth.sin(c * 0.031f + ph * 1.9f)
                    + 9f * open * bell(mid - reach * 0.75f, 0.13f) * (k.curl() < 0 ? -1 : 1);
            float kb = at(k.turnB(), mid) + k.curlSide() * curl * tip
                    + lively * free * (k.great() ? 2.0f : 2.4f) * wave2
                    + 0.8f * Mth.sin(c * 0.027f + ph * 3.1f);
            if (k.great()) kn += strike * (7f * bell(mid - 0.45f, 0.25f) - 5f * bell(mid - 0.1f, 0.12f));   // rears back and whips over
            if (hurt > 0) kb += 5f * hurt * Mth.sin(c * 2.3f + ph + mid * 9f);
            turn(t, u, kn * ds);
            turn(t, b, kb * ds);
            // the air and the turning of the body pull at it, more the further out it is
            float pull = 2.4f * ds * (0.35f + mid);
            float spin = m.turn * 2.2f;
            t.add((m.dragX - spin * p.z) * pull, (m.dragY * 0.9f - Math.abs(m.dragZ) * (k.great() ? -0.15f : 0.2f)) * pull, (m.dragZ + spin * p.x) * pull);
            square(t, u, b);
            p.add(t.x * ds * length, t.y * ds * length, t.z * ds * length);
            float lowest = floor - R[i] * 0.9f;
            if (p.y > lowest) {                                             // it lies down on the ground
                p.y = lowest;
                if (t.y > 0) {
                    t.y *= 0.15f;
                    square(t, u, b);
                }
            }
            // and goes around the body, not through it
            float wide = 0.27f + R[i], deep = 0.17f + R[i];
            float ex = p.x / wide, ez = p.z / deep, in = ex * ex + ez * ez;
            if (mid > 0.12f && p.y > -0.1f && in < 1f && in > 1e-4f) {
                float push = 1f / Mth.sqrt(in);
                p.x = Mth.lerp(0.6f, p.x, p.x * push);
                p.z = Mth.lerp(0.6f, p.z, p.z * push);
            }
            s = next;
        }
    }

    /** The one that comes out of a sleeve, winds around the wrist and plays with its tip. In the arm's space. */
    private static void wind(int side, Motion m, int n, float hurt) {
        float c = m.clock, ph = side * 1.7f + 2f;
        float glide = 0.55f * Mth.sin(c * 0.033f + ph) + (float) Math.PI * (side > 0 ? 0.2f : 0.8f);
        float tight = 0.012f * Mth.sin(c * 0.07f + ph) - 0.012f * hurt;
        float cx = side / 16f;
        for (int i = 0; i < n; i++) {
            float s = i / (float) (n - 1);
            S[i] = s;
            R[i] = 0.060f * (float) Math.pow(1 - Math.pow(s, 2.2) * 0.98f, 0.9) * (1 + 0.07f * Mth.sin(c * 0.1f - s * 9f));
            float a = side * (glide + s * TAU * 2.35f);
            float ca = Mth.cos(a), sa = Mth.sin(a);
            float box = 0.172f / (float) Math.pow(ca * ca * ca * ca + sa * sa * sa * sa, 0.25);   // the sleeve is square
            float loose = smooth(0.66f, 1f, s);
            float rad = (box + R[i] * 0.75f + tight) * smooth(-0.05f, 0.1f, s) + loose * (0.15f + 0.05f * Mth.sin(c * 0.06f + ph));
            float y = (3.4f + 6.0f * s) / 16f + loose * loose * (0.16f + 0.07f * Mth.sin(c * 0.045f + ph * 2f)) + 0.008f * Mth.sin(a * 2f + c * 0.05f);
            AT[i].set(cx + ca * rad + m.dragX * loose * 0.12f, y, sa * rad + m.dragZ * loose * 0.15f);
            N[i].set(-ca, 0, -sa);
        }
        for (int i = 0; i < n; i++) {
            AT[Math.min(i + 1, n - 1)].sub(AT[Math.max(i - 1, 0)], T[i]);
            square(T[i], N[i], B[i]);
        }
    }

    // ---- drawing ---------------------------------------------------------------------------------------------------------

    /** Draws them all. The pose is at the model's root (the parts apply their own places). */
    static void draw(PoseStack pose, MultiBufferSource buffers, ModelPart body, ModelPart rightArm, ModelPart leftArm,
                     AbstractClientPlayer player, int light, float pt, float age, boolean far) {
        Motion m = motion(player, pt, age);
        float swing = player.getAttackAnim(pt);
        float strike = swing <= 0 ? 0 : Mth.sin(Mth.sqrt(swing) * (float) Math.PI);
        float hurt = player.hurtTime > 0 ? Math.max(0, (player.hurtTime - pt) / 10f) : 0;
        int side = player.getMainArm() == HumanoidArm.RIGHT ? -1 : 1;
        boolean small = portrait(view());
        int n = far ? 14 : small ? 20 : 34, around = far || small ? 6 : AROUND;
        if (body.visible) {
            pose.pushPose();
            body.translateAndRotate(pose);
            for (Shape k : SHAPES) {
                bend(k, m, n, k.side() == side ? strike : strike * 0.45f, hurt, player.isCrouching());
                tube(pose.last(), buffers, light, n, around, k.length(), m.clock, k.phase(), far);
            }
            pose.popPose();
        }
        if (far) return;
        for (int hand = -1; hand <= 1; hand += 2) {
            ModelPart arm = hand < 0 ? rightArm : leftArm;
            if (!arm.visible) continue;
            pose.pushPose();
            arm.translateAndRotate(pose);
            wind(hand, m, small ? 24 : MAX, hurt);
            tube(pose.last(), buffers, light, small ? 24 : MAX, around, 2.4f, m.clock, hand * 2f, false);
            pose.popPose();
        }
    }

    /** Those of the mythical form: the same ten, without arms to wind around. The pose is the body's. */
    static void drawForm(PoseStack pose, MultiBufferSource buffers, AbstractClientPlayer player, int light, float pt, float age, boolean far) {
        if (portrait(view())) return;                                       // the form is too big for it: it would lie across the bars
        Motion m = motion(player, pt, age);
        float swing = player.getAttackAnim(pt);
        float strike = swing <= 0 ? 0 : Mth.sin(Mth.sqrt(swing) * (float) Math.PI);
        float hurt = player.hurtTime > 0 ? Math.max(0, (player.hurtTime - pt) / 10f) : 0;
        int n = far ? 14 : 34;
        for (Shape k : SHAPES) {
            bend(k, m, n, strike * (k.side() < 0 ? 1f : 0.6f), hurt, false);
            tube(pose.last(), buffers, light, n, far ? 6 : AROUND, k.length(), m.clock, k.phase(), far);
        }
    }

    private static final Vector3f D = new Vector3f(), V = new Vector3f();

    /** How a tentacle is drawn right now: in the world, in a menu (seen straight on, from no place), or into a shader pack's shadows. */
    private enum View { WORLD, FLAT, SHADOW }

    /** Iris' own question whether it is drawing shadows, if it is there. */
    private static final java.lang.invoke.MethodHandle SHADOWS = shadows();

    private static java.lang.invoke.MethodHandle shadows() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            var lookup = java.lang.invoke.MethodHandles.publicLookup();
            Object iris = lookup.findStatic(api, "getInstance", java.lang.invoke.MethodType.methodType(api)).invoke();
            return lookup.findVirtual(api, "isRenderingShadowPass", java.lang.invoke.MethodType.methodType(boolean.class)).bindTo(iris);
        } catch (Throwable none) {
            return null;
        }
    }

    private static View view() {
        if (RenderSystem.getVertexSorting() == VertexSorting.ORTHOGRAPHIC_Z) return View.FLAT;
        try {
            return SHADOWS != null && (boolean) SHADOWS.invokeExact() ? View.SHADOW : View.WORLD;
        } catch (Throwable broken) {
            return View.WORLD;
        }
    }

    /** The small portrait beside the bars: no more than a thumb's breadth, so the fine parts are left out. */
    private static boolean portrait(View view) {
        return view == View.FLAT && Minecraft.getInstance().screen == null;
    }

    // Every corner of the tentacle being drawn, worked out once for all its layers: place, which way it faces, how far a layer stands off, gloss.
    private static final int ROW = AROUND + 1;
    private static final float[] X = new float[MAX * ROW], Y = new float[MAX * ROW], Z = new float[MAX * ROW], NX = new float[MAX * ROW], NY = new float[MAX * ROW],
            NZ = new float[MAX * ROW], OFF = new float[MAX], GU = new float[MAX * ROW], GV = new float[MAX * ROW];
    private static final boolean[] SEEN = new boolean[MAX * ROW];

    private static void corners(PoseStack.Pose last, int n, int step, View view, Quaternionf eye) {
        Matrix4f m = last.pose();
        float scale = (float) Math.sqrt(m.m00() * m.m00() + m.m01() * m.m01() + m.m02() * m.m02());
        for (int i = 0; i < n; i++) {
            OFF[i] = R[i] * scale;
            for (int j = 0; j <= AROUND; j += step) {
                float c = -COS[j], s = SIN[j];                                  // 0 is the back, half around is the side with the suckers
                D.set(N[i].x * c + B[i].x * s, N[i].y * c + B[i].y * s, N[i].z * c + B[i].z * s);
                float r = R[i] * (1f - 0.12f * Math.abs(c));                    // a little broader than high
                int at = i * ROW + j;
                m.transformPosition(AT[i].x + D.x * r, AT[i].y + D.y * r, AT[i].z + D.z * r, V);
                X[at] = V.x;
                Y[at] = V.y;
                Z[at] = V.z;
                last.transformNormal(D.x, D.y, D.z, V);
                NX[at] = V.x;
                NY[at] = V.y;
                NZ[at] = V.z;
                if (view == View.WORLD) SEEN[at] = X[at] * V.x + Y[at] * V.y + Z[at] * V.z < 0;   // the camera is at zero
                eye.transform(V);
                if (view != View.WORLD) SEEN[at] = view == View.SHADOW || V.z > -0.05f;
                GU[at] = 0.5f + 0.48f * V.x;
                GV[at] = 0.5f - 0.48f * V.y;
            }
        }
    }

    /** A face whose corners all look away lies behind the tentacle itself. */
    private static boolean seen(int a, int step) {
        return SEEN[a] || SEEN[a + step] || SEEN[a + ROW] || SEEN[a + ROW + step];
    }

    private static void corner(VertexConsumer vc, int at, float stand, int color, float u, float v, int light) {
        vc.addVertex(X[at] + NX[at] * stand, Y[at] + NY[at] * stand, Z[at] + NZ[at] * stand, color, u, v, OverlayTexture.NO_OVERLAY, light, NX[at], NY[at], NZ[at]);
    }

    private static void tube(PoseStack.Pose last, MultiBufferSource buffers, int light, int n, int around, float length, float clock, float phase, boolean far) {
        View view = view();
        boolean plain = far || view == View.SHADOW;
        int step = AROUND / around;
        Quaternionf eye = new Quaternionf(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation()).conjugate();
        corners(last, n, step, view, eye);
        VertexConsumer skin = buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        for (int i = 0; i < n - 1; i++) {
            int dark = skin(S[i]), next = skin(S[i + 1]);
            for (int j = 0; j < AROUND; j += step) {
                int a = i * ROW + j;
                if (!seen(a, step)) continue;
                float u0 = j / (float) AROUND * SKIN_U, u1 = (j + step) / (float) AROUND * SKIN_U;
                corner(skin, a, 0, dark, u0, S[i], light);
                corner(skin, a + step, 0, dark, u1, S[i], light);
                corner(skin, a + ROW + step, 0, next, u1, S[i + 1], light);
                corner(skin, a + ROW, 0, next, u0, S[i + 1], light);
            }
        }
        if (plain) return;
        boolean small = portrait(view);
        if (!small) suckers(skin, last, n, length, light, view);

        float lit = Math.max(LightTexture.block(light), LightTexture.sky(light)) / 15f;
        int shine = (int) (255 * (0.3f + 0.7f * lit));
        VertexConsumer gloss = buffers.getBuffer(RenderType.entityTranslucentEmissive(GLOSS));
        for (int i = 0; i < n - 1; i++) {
            int one = (int) (shine * smooth(0f, 0.15f, S[i])) << 24 | 0xFFFFFF, two = (int) (shine * smooth(0f, 0.15f, S[i + 1])) << 24 | 0xFFFFFF;
            float o = OFF[i] * 0.004f, p = OFF[i + 1] * 0.004f;
            for (int j = 0; j < AROUND; j += step) {
                int a = i * ROW + j, b = a + step, c = b + ROW, d = a + ROW;
                if (!seen(a, step)) continue;
                corner(gloss, a, o, one, GU[a], GV[a], LightTexture.FULL_BRIGHT);
                corner(gloss, b, o, one, GU[b], GV[b], LightTexture.FULL_BRIGHT);
                corner(gloss, c, p, two, GU[c], GV[c], LightTexture.FULL_BRIGHT);
                corner(gloss, d, p, two, GU[d], GV[d], LightTexture.FULL_BRIGHT);
            }
        }
        if (small) return;
        VertexConsumer runes = buffers.getBuffer(RenderType.entityTranslucentEmissive(RUNES));
        for (int i = 0; i < n - 1; i++) {
            int one = glow(S[i], clock, phase) << 24 | 0xFFFFFF, two = glow(S[i + 1], clock, phase) << 24 | 0xFFFFFF;
            float o = OFF[i] * 0.008f, p = OFF[i + 1] * 0.008f;
            for (int j = 0; j < AROUND; j += step) {
                int a = i * ROW + j;
                if (!seen(a, step)) continue;
                float u0 = j / (float) AROUND, u1 = (j + step) / (float) AROUND;
                corner(runes, a, o, one, u0, S[i], LightTexture.FULL_BRIGHT);
                corner(runes, a + step, o, one, u1, S[i], LightTexture.FULL_BRIGHT);
                corner(runes, a + ROW + step, p, two, u1, S[i + 1], LightTexture.FULL_BRIGHT);
                corner(runes, a + ROW, p, two, u0, S[i + 1], LightTexture.FULL_BRIGHT);
            }
        }
    }

    /** Dark where it leaves the cloak. */
    private static int skin(float s) {
        int shade = (int) (255 * (0.55f + 0.45f * smooth(0f, 0.22f, s)));
        return 0xFF000000 | shade << 16 | shade << 8 | shade;
    }

    /** A light that wanders from the root to the tip, then rests. */
    private static int glow(float s, float clock, float phase) {
        float x = clock / 110f + phase * 0.37f;
        x = (x - Mth.floor(x)) * 2.2f - 0.3f;
        return (int) (30 + 200 * bell(s - x, 0.16f));
    }

    /** Two rows of cups along the underside, smaller and closer together towards the tip. */
    private static final Vector3f SIDE = new Vector3f();                       // which way a cup opens

    private static void suckers(VertexConsumer vc, PoseStack.Pose last, int n, float length, int light, View view) {
        int i = 0, row = 0;
        Vector3f side = new Vector3f(), up = new Vector3f(), at = new Vector3f(), along = new Vector3f();
        for (float s = 0.17f; s < 0.95f; row++) {
            while (i < n - 2 && S[i + 1] < s) i++;
            float f = Mth.clamp((s - S[i]) / (S[i + 1] - S[i]), 0f, 1f);
            float r = Mth.lerp(f, R[i], R[i + 1]);
            s += Math.max(0.011f, r * 0.62f / length);
            float a = row % 2 == 0 ? 0.48f : -0.48f;
            float ca = Mth.cos(a), sa = Mth.sin(a);
            N[i].lerp(N[i + 1], f, up).normalize();
            B[i].lerp(B[i + 1], f, side).normalize();
            T[i].lerp(T[i + 1], f, along).normalize();
            D.set(up).mul(ca).add(side.x * sa, side.y * sa, side.z * sa);
            side.mul(ca).sub(up.x * sa, up.y * sa, up.z * sa);
            AT[i].lerp(AT[i + 1], f, at);
            at.add(D.x * r * 0.84f, D.y * r * 0.84f, D.z * r * 0.84f);
            if (view == View.WORLD) {                                           // the cups on the far side are hidden, but those at the edge stick out
                last.pose().transformPosition(at, V);
                float away = V.length();
                last.transformNormal(D.x, D.y, D.z, SIDE);
                if (V.dot(SIDE) > 0.45f * away) continue;
            }
            last.transformNormal(D.x, D.y, D.z, SIDE);
            float wide = r * 0.40f, high = r * 0.20f;
            final int sides = 6;
            for (int q = 0; q < sides; q++) {                               // the cup's wall
                float a0 = TAU * q / sides, a1 = TAU * (q + 1) / sides;
                cup(vc, last, at, side, along, a0, wide, 0, light);
                cup(vc, last, at, side, along, a1, wide, 0, light);
                cup(vc, last, at, side, along, a1, wide * 0.86f, high, light);
                cup(vc, last, at, side, along, a0, wide * 0.86f, high, light);
            }
            for (int q = 0; q < 4; q++) {                                   // and its mouth
                float u = q == 0 || q == 3 ? 0 : 1, v = q < 2 ? 0 : 1;
                float x = (u * 2 - 1) * wide, y = (v * 2 - 1) * wide;
                last.pose().transformPosition(at.x + side.x * x + along.x * y + D.x * high, at.y + side.y * x + along.y * y + D.y * high, at.z + side.z * x + along.z * y + D.z * high, V);
                vc.addVertex(V.x, V.y, V.z, -1, SKIN_U + (1 - SKIN_U) * u, v / 12f, OverlayTexture.NO_OVERLAY, light, SIDE.x, SIDE.y, SIDE.z);
            }
        }
    }

    private static void cup(VertexConsumer vc, PoseStack.Pose last, Vector3f at, Vector3f x, Vector3f y, float a, float r, float high, int light) {
        float c = Mth.cos(a) * r, s = Mth.sin(a) * r;
        last.pose().transformPosition(at.x + x.x * c + y.x * s + D.x * high, at.y + x.y * c + y.y * s + D.y * high, at.z + x.z * c + y.z * s + D.z * high, V);
        vc.addVertex(V.x, V.y, V.z, -1, SKIN_U + (1 - SKIN_U) * 0.5f, 1.5f / 12f, OverlayTexture.NO_OVERLAY, light, SIDE.x, SIDE.y, SIDE.z);
    }

    private LordTentacles() {}
}
