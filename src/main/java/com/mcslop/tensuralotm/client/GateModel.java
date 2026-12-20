package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;

/**
 * A mesh of the castle (the Door of Light, the Fool's sign), made in Blender and kept on the graphics card; the shader
 * castle_gate moves and lights it, so it costs the processor next to nothing. One vertex carries its place, the middle it
 * coils about (as UV), and as its colour: what it is made of, its phase, how freely it moves, and how much light reaches it.
 */
final class GateModel {
    static ShaderInstance shader;

    private final String name;
    private VertexBuffer buffer;
    private boolean failed;

    GateModel(String name) {
        this.name = name;
    }

    private void load() {
        failed = true;                                                         // until it has gone well: never try again every frame
        var id = TensuraLotm.id("castle/" + name + ".bin");
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Minecraft.getInstance().getResourceManager().open(id), 1 << 16))) {
            int vertices = in.readInt(), quads = in.readInt();
            float[] place = new float[vertices * 5];
            byte[] rest = new byte[vertices * 8];
            for (int i = 0; i < vertices; i++) {
                for (int k = 0; k < 5; k++) place[i * 5 + k] = in.readShort() / 400f;
                in.readFully(rest, i * 8, 8);
            }
            try (ByteBufferBuilder bytes = new ByteBufferBuilder(quads * 4 * DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL.getVertexSize() + 64)) {
                BufferBuilder b = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
                for (int i = 0; i < quads * 4; i++) {
                    int v = in.readInt(), p = v * 5, r = v * 8;
                    // Blender: x across, y away from the viewer, z up. Here: x away from the viewer, y up, z across.
                    b.addVertex(place[p + 1], place[p + 2], place[p]).setUv(place[p + 3], place[p + 4])
                            .setColor(rest[r] & 255, rest[r + 1] & 255, rest[r + 2] & 255, rest[r + 3] & 255)
                            .setNormal(rest[r + 5] / 127f, rest[r + 6] / 127f, rest[r + 4] / 127f);
                }
                MeshData mesh = b.buildOrThrow();
                buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
                buffer.bind();
                buffer.upload(mesh);
                VertexBuffer.unbind();
            }
            failed = false;
        } catch (IOException | RuntimeException ex) {
            TensuraLotm.LOGGER.error("The castle's {} cannot be shown", name, ex);
        }
    }

    /**
     * @param shown   how far it has come, 0 to 1
     * @param climbed steps that shine, 0 to 10
     * @param awake   whether the Door may be opened right now
     */
    void draw(CastleScenery.Frame f, float x, float y, float z, float shown, float climbed, boolean awake) {
        draw(f, x, y, z, 0, 1, shown, climbed, awake);
    }

    /** @param turn radians about the upright; at 0 the Door looks west */
    void draw(CastleScenery.Frame f, double x, double y, double z, float turn, float size, float shown, float climbed, boolean awake) {
        if (buffer == null && !failed) load();
        if (buffer == null || shader == null) return;
        shader.safeGetUniform("Time").set(f.time());
        shader.safeGetUniform("Shown").set(shown);
        shader.safeGetUniform("Climbed").set(climbed);
        shader.safeGetUniform("Awake").set(awake ? 1f : 0f);
        Vector3f eye = new Vector3f((float) (f.x() - x), (float) (f.y() - y), (float) (f.z() - z)).rotateY(-turn).div(size);
        shader.safeGetUniform("Eye").set(eye.x, eye.y, eye.z);
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()).translate((float) (x - f.x()), (float) (y - f.y()), (float) (z - f.z())).rotateY(turn).scale(size);
        buffer.bind();
        buffer.drawWithShader(view, RenderSystem.getProjectionMatrix(), shader);
        VertexBuffer.unbind();
    }
}
