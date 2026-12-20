package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.link.PowerLooks;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Draws somebody a second time, without colour and half transparent: an after-image, or a self that history no longer holds to. */
final class PaleDoubles {
    private PaleDoubles() {}

    private static final Pattern TEXTURE = Pattern.compile("Optional\\[([a-z0-9_.-]+:[a-z0-9_./-]+)]");
    /** For every way of drawing a creature the same picture see-through, or null where there is none to find. */
    private static final Map<RenderType, RenderType[]> THROUGH = new WeakHashMap<>();
    private static boolean drawing;

    private static RenderType through(RenderType type) {
        if (type.format() != DefaultVertexFormat.NEW_ENTITY) return null;                  // no names, no shadows, no glint
        return THROUGH.computeIfAbsent(type, t -> {
            Matcher m = TEXTURE.matcher(t.toString());
            return new RenderType[]{m.find() ? RenderType.entityTranslucent(ResourceLocation.parse(m.group(1))) : null};
        })[0];
    }

    /** Call it before anything else is set up for drawing: it leaves the state of the last creature behind. */
    static void draw(Entity e, CastleScenery.Frame f, Vec3 at, float partial, float red, float green, float blue, float alpha) {
        draw(e, f, at, partial, red, green, blue, alpha, 0);
    }

    /** @param white how much of its own picture is lost in white, up to 15 */
    static void draw(Entity e, CastleScenery.Frame f, Vec3 at, float partial, float red, float green, float blue, float alpha, int white) {
        Minecraft mc = Minecraft.getInstance();
        if (drawing || alpha < 0.02f || e.isInvisible() || mc.player != null && PowerLooks.unseen(e, mc.player)) return;
        var entities = mc.getEntityRenderDispatcher();
        MultiBufferSource.BufferSource real = mc.renderBuffers().bufferSource();
        MultiBufferSource pale = type -> {
            RenderType to = through(type);
            return to == null ? Nothing.HERE : new Pale(real.getBuffer(to), red, green, blue, alpha, white);
        };
        drawing = true;
        entities.setRenderShadow(false);
        try {
            entities.render(e, at.x - f.x(), at.y - f.y(), at.z - f.z(), Mth.lerp(partial, e.yRotO, e.getYRot()), partial, new PoseStack(), pale, entities.getPackedLightCoords(e, partial));
            real.endBatch();
        } finally {
            entities.setRenderShadow(mc.options.entityShadows().get());
            drawing = false;
        }
    }

    /** Takes the colour out of what passes through it. */
    private record Pale(VertexConsumer to, float red, float green, float blue, float alpha, int white) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            to.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            to.setColor((int) (255 * red), (int) (255 * green), (int) (255 * blue), (int) (a * alpha));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            to.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            to.setUv1(white, 10);                                                             // not red from a blow
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            to.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            to.setNormal(x, y, z);
            return this;
        }
    }

    /** Where everything goes that a double does not have. */
    private enum Nothing implements VertexConsumer {
        HERE;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }
}
