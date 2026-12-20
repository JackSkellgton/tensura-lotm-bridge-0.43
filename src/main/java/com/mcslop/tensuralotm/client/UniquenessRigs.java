package com.mcslop.tensuralotm.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Vector3f;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/**
 * The living parts of the worn Uniquenesses, rebuilt every frame instead of drawn as baked models
 * (shapes: blender/uniqueness_models.py, which writes rigs/uniqueness_rigs.json):
 *  - the Worms of Time on the Error's gloves (the Lord's tentacles have a class of their own, LordTentacles);
 *  - the Fool's long cloak: a grid hanging from the shoulders that swings back and sideways with the vanilla cape's
 *    physics, ripples in an idle breeze that freshens now and then, swings out when the Fool turns and flutters on the run.
 * Everything is in the body part's model space (blocks, Y down, +Z behind). If the rig cannot be read, the baked models
 * (fool_cloak) are drawn instead.
 */
public final class UniquenessRigs {
    private static boolean tried;
    private static Cloak cloak;
    private static float[] uvCoat, uvGilt;

    private record Cloak(int rows, int cols, float thickness, Vector3f[] points) {}

    static boolean available() {
        if (!tried) {
            tried = true;
            try {
                load();
            } catch (Exception e) {
                TensuraLotm.LOGGER.warn("Uniqueness rigs could not be read, the baked models are drawn instead", e);
                cloak = null;
            }
        }
        return cloak != null;
    }

    private static void load() throws Exception {
        var res = Minecraft.getInstance().getResourceManager().getResource(TensuraLotm.id("rigs/uniqueness_rigs.json"));
        if (res.isEmpty()) return;
        JsonObject root;
        try (Reader r = new InputStreamReader(res.get().open(), StandardCharsets.UTF_8)) {
            root = JsonParser.parseReader(r).getAsJsonObject();
        }
        JsonObject pal = root.getAsJsonObject("palette");
        uvCoat = uv(pal, "coat");
        uvGilt = uv(pal, "gilt");
        JsonObject c = root.getAsJsonObject("cloak");
        cloak = new Cloak(c.get("rows").getAsInt(), c.get("cols").getAsInt(), c.get("thickness").getAsFloat(), points(c.getAsJsonArray("points")));
    }

    private static float[] uv(JsonObject pal, String name) {
        JsonArray a = pal.getAsJsonArray(name);
        return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat()};
    }

    private static Vector3f[] points(JsonArray a) {
        Vector3f[] out = new Vector3f[a.size()];
        for (int i = 0; i < out.length; i++) {
            JsonArray p = a.get(i).getAsJsonArray();
            out[i] = new Vector3f(p.get(0).getAsFloat(), p.get(1).getAsFloat(), p.get(2).getAsFloat());
        }
        return out;
    }

    // ---- the Fool's cloak ----------------------------------------------------------------------------------------------

    /** Draws the cloak. The pose is at the body part. */
    static void cloak(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float pt, float age, float rightLeg, float leftLeg) {
        Cloak c = cloak;
        int rows = c.rows(), cols = c.cols();
        // the vanilla cape's physics (CapeLayer)
        double dx = Mth.lerp(pt, player.xCloakO, player.xCloak) - Mth.lerp(pt, player.xo, player.getX());
        double dy = Mth.lerp(pt, player.yCloakO, player.yCloak) - Mth.lerp(pt, player.yo, player.getY());
        double dz = Mth.lerp(pt, player.zCloakO, player.zCloak) - Mth.lerp(pt, player.zo, player.getZ());
        float yaw = Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
        double sin = Mth.sin(yaw), cos = -Mth.cos(yaw);
        float fall = Mth.clamp((float) dy * 10f, -6f, 32f);
        float back = Mth.clamp((float) (dx * sin + dz * cos) * 100f, 0f, 150f);
        float sideways = Mth.clamp((float) (dx * cos - dz * sin) * 100f, -20f, 20f);
        float bob = Mth.lerp(pt, player.oBob, player.bob);
        fall += Mth.sin(Mth.lerp(pt, player.walkDistO, player.walkDist) * 6f) * 32f * bob;
        float lift = Mth.clamp((back / 2f + fall) * 0.55f, -4f, 65f) * Mth.DEG_TO_RAD;
        float side = sideways / 2f * 0.6f * Mth.DEG_TO_RAD;
        float crouch = player.isCrouching() ? 0.2f : 0f;                     // clear of the legs, which step back when crouching
        float speed = Math.min(1f, back / 60f);
        LordTentacles.Motion motion = LordTentacles.motion(player, pt, age);
        // a breeze that comes and goes lifts the hem; a quick turn swings the cloak out to the side and opens it
        float gust = Math.max(0f, Mth.sin(age * 0.021f) + 0.6f * Mth.sin(age * 0.047f + 1.1f) - 0.35f);
        lift += (0.05f + 0.09f * gust + 0.22f * Math.abs(motion.turn) + 0.06f * motion.alert) * (1f - 0.5f * speed);
        side -= motion.turn * 0.75f;
        float open = 0.04f + 0.07f * gust + 0.22f * Math.abs(motion.turn) + 0.10f * motion.alert;

        Vector3f[] p = new Vector3f[rows * cols];
        for (int r = 0; r < rows; r++) {
            float s = r / (float) (rows - 1);
            float a = crouch + lift * (float) Math.pow(s, 0.9);
            float ca = Mth.cos(a), sa = Mth.sin(a);
            for (int k = 0; k < cols; k++) {
                Vector3f rest = c.points()[r * cols + k], top = c.points()[k];
                float ry = rest.y - top.y, rz = rest.z - top.z;
                float y = ry * ca - rz * sa, z = ry * sa + rz * ca;
                float ripple = ((0.014f + 0.016f * gust + 0.035f * speed) * Mth.sin(motion.clock * 0.16f - s * 5.5f + k * 0.7f)
                        + 0.016f * Mth.sin(motion.clock * 0.071f + k * 1.9f - s * 2.2f)) * s;
                float x = rest.x * (1f + open * s * s) + y * Mth.sin(side * s) + 0.010f * Mth.sin(motion.clock * 0.13f + k * 1.3f - s * 4f) * s;
                // a leg that steps back takes the cloth along, so the coat below never shows through
                float below = top.y + y - 0.72f;
                float leg = Math.max(x < 0.09f ? rightLeg : 0, x > -0.09f ? leftLeg : 0);   // in the middle, whichever is further back
                if (leg > 0.02f && below > -0.28f * Mth.sin(leg) && !player.isPassenger()) {
                    float bent = Math.min(leg, 1.4f), ls = Mth.sin(bent), lc = Mth.cos(bent);
                    float reach = Math.min(below * ls / lc + 0.26f / lc, 0.90f * ls + 0.26f * lc) + 0.05f;
                    z = Math.max(z, reach - top.z);
                }
                p[r * cols + k] = new Vector3f(x, top.y + y, top.z + z + ripple);
            }
        }
        Vector3f[] nrm = new Vector3f[rows * cols];
        for (int r = 0; r < rows; r++) {
            for (int k = 0; k < cols; k++) {
                Vector3f du = new Vector3f(p[r * cols + Math.min(k + 1, cols - 1)]).sub(p[r * cols + Math.max(k - 1, 0)]);
                Vector3f dv = new Vector3f(p[Math.min(r + 1, rows - 1) * cols + k]).sub(p[Math.max(r - 1, 0) * cols + k]);
                Vector3f nn = du.cross(dv);
                if (nn.lengthSquared() < 1e-10f) nn.set(0, 0, 1);
                nn.normalize();
                if (nn.z < 0) nn.negate();                                   // outwards, away from the body
                nrm[r * cols + k] = nn;
            }
        }
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        TextureAtlasSprite sprite = palette();
        PoseStack.Pose last = pose.last();
        float cu = sprite.getU(uvCoat[0]), cv = sprite.getV(uvCoat[1]);
        float gu = sprite.getU(uvGilt[0]), gv = sprite.getV(uvGilt[1]);
        float h = c.thickness() / 2f;
        for (int side2 = -1; side2 <= 1; side2 += 2) {                     // the outer and the inner face
            for (int r = 0; r < rows - 1; r++) {
                for (int k = 0; k < cols - 1; k++) {
                    int[] ids = {r * cols + k, r * cols + k + 1, (r + 1) * cols + k + 1, (r + 1) * cols + k};
                    for (int id : ids) {
                        Vector3f nn = new Vector3f(nrm[id]).mul(side2);
                        vertex(vc, last, new Vector3f(p[id]).add(new Vector3f(nrm[id]).mul(h * side2)), nn, cu, cv, light);
                    }
                }
            }
        }
        // gold piping down both edges, on both faces
        float w = 0.11f / 16f;
        for (int k : new int[]{0, cols - 1}) {
            float out = k == 0 ? -1 : 1;
            for (int side2 = -1; side2 <= 1; side2 += 2) {
                for (int r = 0; r < rows - 2; r++) {
                    int a = r * cols + k, b = (r + 1) * cols + k;
                    Vector3f na = new Vector3f(nrm[a]).mul(side2), nb = new Vector3f(nrm[b]).mul(side2);
                    Vector3f pa = new Vector3f(p[a]).add(new Vector3f(nrm[a]).mul((h + 0.004f) * side2));
                    Vector3f pb = new Vector3f(p[b]).add(new Vector3f(nrm[b]).mul((h + 0.004f) * side2));
                    vertex(vc, last, new Vector3f(pa).add(-w * out, 0, 0), na, gu, gv, light);
                    vertex(vc, last, new Vector3f(pa).add(w * out * 1.5f, 0, 0), na, gu, gv, light);
                    vertex(vc, last, new Vector3f(pb).add(w * out * 1.5f, 0, 0), nb, gu, gv, light);
                    vertex(vc, last, new Vector3f(pb).add(-w * out, 0, 0), nb, gu, gv, light);
                }
            }
        }
    }

    /** Palette cells of the worm threads: pale star-light and Error blue, alternating like the rings of a Worm of Time. */
    private static final float[] THREAD_LIGHT = {60 / 64f, 4 / 64f}, THREAD_BLUE = {52 / 64f, 4 / 64f};

    /**
     * Worms of Time trailing from an Error glove: three thin ring-banded threads hang from the fingertips, writhe slowly
     * and stream back as the arm swings. Drawn in the arm's space; {@code side} is -1 for the right hand, 1 for the left.
     */
    static void threads(PoseStack pose, MultiBufferSource buffers, float age, float swing, int side) {
        TextureAtlasSprite sprite = palette();
        float lu = sprite.getU(THREAD_LIGHT[0]), lv = sprite.getV(THREAD_LIGHT[1]);
        float bu = sprite.getU(THREAD_BLUE[0]), bv = sprite.getV(THREAD_BLUE[1]);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose last = pose.last();
        int light = 0xF000F0;
        final int segs = 10;
        for (int k = 0; k < 3; k++) {
            float phase = k * 2.1f + (side > 0 ? 1.3f : 0f);
            float x0 = (side * 1.0f + (k - 1) * 1.1f) / 16f, z0 = ((k - 1) * 0.9f) / 16f;
            float length = (7.5f + 2.5f * Mth.sin(age * 0.031f + phase)) / 16f;   // the worms stretch and draw back
            Vector3f prev = new Vector3f(x0, 10.4f / 16f, z0);
            for (int i = 1; i <= segs; i++) {
                float t = i / (float) segs;
                float wob = t * t;
                Vector3f p = new Vector3f(
                        x0 + side * t * 0.06f + Mth.sin(age * 0.13f + phase + t * 5f) * 0.07f * wob,
                        10.4f / 16f + t * length,
                        z0 + Mth.cos(age * 0.11f + phase + t * 4f) * 0.06f * wob + swing * 0.35f * wob);
                float w0 = 0.018f * (1.15f - (t - 1f / segs)), w1 = 0.018f * (1.15f - t);
                boolean ring = i % 2 == 0;
                float u = ring ? bu : lu, v = ring ? bv : lv;
                Vector3f n = new Vector3f(0, 0, 1);
                // two crossed ribbons, so the thread reads from any side
                vertex(vc, last, new Vector3f(prev).add(-w0, 0, 0), n, u, v, light);
                vertex(vc, last, new Vector3f(prev).add(w0, 0, 0), n, u, v, light);
                vertex(vc, last, new Vector3f(p).add(w1, 0, 0), n, u, v, light);
                vertex(vc, last, new Vector3f(p).add(-w1, 0, 0), n, u, v, light);
                Vector3f m = new Vector3f(1, 0, 0);
                vertex(vc, last, new Vector3f(prev).add(0, 0, -w0), m, u, v, light);
                vertex(vc, last, new Vector3f(prev).add(0, 0, w0), m, u, v, light);
                vertex(vc, last, new Vector3f(p).add(0, 0, w1), m, u, v, light);
                vertex(vc, last, new Vector3f(p).add(0, 0, -w1), m, u, v, light);
                prev = p;
            }
        }
    }

    private static TextureAtlasSprite palette() {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(TensuraLotm.id("item/uniqueness_palette"));
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose last, Vector3f p, Vector3f n, float u, float v, int light) {
        vc.addVertex(last, p.x, p.y, p.z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(last, n.x, n.y, n.z);
    }

    private UniquenessRigs() {}
}
