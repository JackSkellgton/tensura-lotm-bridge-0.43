package com.mcslop.tensuralotm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A baked model unpacked once into plain numbers. The game's own way unpacks every face again each time it is drawn and throws the result away, which adds
 * up with models of thousands of faces.
 */
final class QuadMesh {
    private static final int PER_VERTEX = 8;
    private static final Map<BakedModel, QuadMesh> KNOWN = new WeakHashMap<>();       // anew when the models are loaded anew

    private final float[] data;                                                       // x y z u v nx ny nz
    final int faces;

    QuadMesh(List<BakedQuad> quads) {
        faces = quads.size();
        data = new float[faces * 4 * PER_VERTEX];
        int at = 0;
        for (BakedQuad quad : quads) {
            int[] v = quad.getVertices();
            int stride = v.length / 4;
            var side = quad.getDirection().getNormal();
            for (int i = 0; i < 4; i++) {
                int from = i * stride, normal = v[from + 7];
                data[at++] = Float.intBitsToFloat(v[from]);
                data[at++] = Float.intBitsToFloat(v[from + 1]);
                data[at++] = Float.intBitsToFloat(v[from + 2]);
                data[at++] = Float.intBitsToFloat(v[from + 4]);
                data[at++] = Float.intBitsToFloat(v[from + 5]);
                boolean own = (normal & 0xFFFFFF) != 0;                                // otherwise the face's
                data[at++] = own ? (byte) normal / 127f : side.getX();
                data[at++] = own ? (byte) (normal >> 8) / 127f : side.getY();
                data[at++] = own ? (byte) (normal >> 16) / 127f : side.getZ();
            }
        }
    }

    static QuadMesh of(BakedModel model) {
        return KNOWN.computeIfAbsent(model, m -> new QuadMesh(m.getQuads(null, null, RandomSource.create(0), ModelData.EMPTY, null)));
    }

    void draw(PoseStack.Pose pose, VertexConsumer to, int light, int overlay) {
        draw(pose, to, faces, 1, light, overlay);
    }

    /** The first so many faces, at a brightness of 0 to 1. */
    void draw(PoseStack.Pose pose, VertexConsumer to, int count, float bright, int light, int overlay) {
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        int shade = Math.round(Math.clamp(bright, 0f, 1f) * 255), color = 0xFF000000 | shade << 16 | shade << 8 | shade;
        float xx = m.m00(), xy = m.m10(), xz = m.m20(), xw = m.m30(), yx = m.m01(), yy = m.m11(), yz = m.m21(), yw = m.m31(), zx = m.m02(), zy = m.m12(), zz = m.m22(), zw = m.m32();
        float ax = n.m00(), ay = n.m10(), az = n.m20(), bx = n.m01(), by = n.m11(), bz = n.m21(), cx = n.m02(), cy = n.m12(), cz = n.m22();
        float[] d = data;
        for (int i = 0, end = Math.min(count, faces) * 4 * PER_VERTEX; i < end; i += PER_VERTEX) {
            float x = d[i], y = d[i + 1], z = d[i + 2], s = d[i + 5], t = d[i + 6], r = d[i + 7];
            float nx = ax * s + ay * t + az * r, ny = bx * s + by * t + bz * r, nz = cx * s + cy * t + cz * r;
            float length = nx * nx + ny * ny + nz * nz;
            if (length > 1.02f || length < 0.98f && length > 1e-8f) {                  // the pose is scaled
                float one = 1 / (float) Math.sqrt(length);
                nx *= one;
                ny *= one;
                nz *= one;
            }
            to.addVertex(xx * x + xy * y + xz * z + xw, yx * x + yy * y + yz * z + yw, zx * x + zy * y + zz * z + zw, color, d[i + 3], d[i + 4], overlay, light, nx, ny, nz);
        }
    }
}
