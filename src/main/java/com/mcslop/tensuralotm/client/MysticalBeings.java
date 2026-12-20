package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.artifact.AntigonusPuppetItem;
import com.mcslop.tensuralotm.artifact.ArtifactFx;
import com.mcslop.tensuralotm.artifact.ArtifactItems;
import com.mcslop.tensuralotm.artifact.SpiritMirrorItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.NotNull;

/**
 * Two Sealed Artifacts outside a hand: the Antigonus Family Puppet sitting somewhere, its head turning in jerks, and what comes out of the Spirit
 * Medium's Mirror, together with what somebody who looks into it sees.
 */
public final class MysticalBeings {
    private MysticalBeings() {}

    private static final ModelResourceLocation HEAD = model("antigonus_puppet_head"), BODY = model("antigonus_puppet_body"), SHADE = model("mirror_shade"), HAND = model("pale_hand"),
            HEAD_FAR = model("far/antigonus_puppet_head"), BODY_FAR = model("far/antigonus_puppet_body"), SHADE_FAR = model("far/mirror_shade");

    private static ModelResourceLocation model(String name) {
        return ModelResourceLocation.standalone(TensuraLotm.id("item/" + name));
    }

    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (ModelResourceLocation m : new ModelResourceLocation[]{HEAD, BODY, SHADE, HAND, HEAD_FAR, BODY_FAR, SHADE_FAR}) event.register(m);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ArtifactItems.DOLL.get(), DollRenderer::new);
        event.registerEntityRenderer(ArtifactItems.SHADE.get(), ShadeRenderer::new);
    }

    /** Draws one of our models; its middle is at half a block, so (0, 0, 0) is its lower corner. */
    private static void draw(ModelResourceLocation which, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(which);
        VertexConsumer to = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        QuadMesh.of(model).draw(pose.last(), to, light, overlay);
    }

    /** Whether its small parts can no longer be seen from here, so that a lighter model will do. */
    private static boolean far(Entity e) {
        return e.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > 7 * 7;
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    // ---- the puppet --------------------------------------------------------------------------------------------------------------
    static final class DollRenderer extends EntityRenderer<AntigonusPuppetItem.Doll> {
        private static final float NECK = 7 / 16f;

        DollRenderer(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.35f;
        }

        @Override
        public void render(@NotNull AntigonusPuppetItem.Doll e, float yaw, float partial, @NotNull PoseStack pose, @NotNull MultiBufferSource buffers, int light) {
            float time = e.tickCount + partial, shiver = e.wild() ? Mth.sin(time * 2.1f) * 2.2f : 0;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-yaw + shiver));
            pose.pushPose();
            pose.translate(-0.5f, 0, -0.5f);
            draw(far(e) ? BODY_FAR : BODY, pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            pose.translate(0, NECK, 0);
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.lerp(partial, e.headYawO, e.headYaw)));
            pose.mulPose(Axis.ZP.rotationDegrees(e.wild() ? 16 * Mth.sin(Mth.floor(time / 5) * 2.4f) : 5 * Mth.sin(Mth.floor(time / 34) * 1.9f)));
            pose.translate(-0.5f, -NECK, -0.5f);
            draw(far(e) ? HEAD_FAR : HEAD, pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
            super.render(e, yaw, partial, pose, buffers, light);
        }

        @Override
        public @NotNull ResourceLocation getTextureLocation(@NotNull AntigonusPuppetItem.Doll e) {
            return InventoryMenu.BLOCK_ATLAS;
        }
    }

    /** Whether this one hangs in the puppet's threads. */
    public static boolean inStrings(Entity e) {
        if (ArtifactFx.CLIENT.isEmpty()) return false;
        for (ArtifactFx.Shown s : ArtifactFx.CLIENT.values()) if (s.kind() == ArtifactFx.Kind.STRINGS && s.others().contains(e.getId())) return true;
        return false;
    }

    // ---- out of the mirror ---------------------------------------------------------------------------------------------------------
    /** While a reflection is drawn, which is drawn as the one it reflects: it bears no name. */
    private static boolean reflecting;

    @SubscribeEvent
    public static void onName(RenderNameTagEvent event) {
        if (reflecting) event.setCanRender(TriState.FALSE);
    }

    static final class ShadeRenderer extends EntityRenderer<SpiritMirrorItem.Shade> {
        ShadeRenderer(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 0.4f;
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public void render(@NotNull SpiritMirrorItem.Shade e, float yaw, float partial, @NotNull PoseStack pose, @NotNull MultiBufferSource buffers, int light) {
            float time = e.tickCount + partial, here = smooth(time / 14f) * smooth((SpiritMirrorItem.Shade.STAYS - time) / 14f);
            if (here <= 0.01f) return;
            float body = Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot);
            LivingEntity looker = e.reflection() ? e.looker() : null;
            pose.pushPose();
            if (looker != null && !reflecting) {
                int dim = LightTexture.pack(Math.min(4, LightTexture.block(light)), Math.min(5, LightTexture.sky(light)));          // a reflection in dark glass
                pose.scale(here, 1, here);
                pose.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partial, looker.yBodyRotO, looker.yBodyRot) - body));
                reflecting = true;
                try {
                    ((EntityRenderer) entityRenderDispatcher.getRenderer(looker)).render(looker, looker.getYRot(), partial, pose, buffers, dim);
                } finally {
                    reflecting = false;
                }
            } else {
                pose.mulPose(Axis.YP.rotationDegrees(-body));
                pose.translate(0, 0.10f + 0.06f * Mth.sin(time * 0.09f + e.getId()) - 1.6f * (1 - here), 0);                        // it rises, and floats
                pose.mulPose(Axis.XP.rotationDegrees(4 + 3 * Mth.sin(time * 0.07f)));
                pose.scale(2, 2 * (0.4f + 0.6f * here), 2);
                pose.translate(-0.5f, 0, -0.5f);
                draw(far(e) ? SHADE_FAR : SHADE, pose, buffers, light, OverlayTexture.pack(0, OverlayTexture.v(e.hurtTime > 0)));
            }
            pose.popPose();
            super.render(e, yaw, partial, pose, buffers, light);
        }

        @Override
        public @NotNull ResourceLocation getTextureLocation(@NotNull SpiritMirrorItem.Shade e) {
            return InventoryMenu.BLOCK_ATLAS;
        }
    }

    /** Pale hands out of the ground that hold on to somebody. */
    static void hands(Minecraft mc, PoseStack pose, Vec3 cam, LivingEntity e, float age, float left, float partial) {
        Vec3 at = e.getPosition(partial);
        int light = mc.getEntityRenderDispatcher().getPackedLightCoords(e, partial), n = 7;
        float wide = Math.max(0.34f, e.getBbWidth() * 0.62f), tall = Mth.clamp(e.getBbHeight() / 1.8f, 0.6f, 2.5f), time = mc.level.getGameTime() % 72000 + partial;
        var buffers = mc.renderBuffers().bufferSource();
        for (int i = 0; i < n; i++) {
            float own = CastleScenery.hash(i + e.getId() * 17, 71), up = smooth((age - own * 10) / 9f) * smooth(left / 10f);
            if (up <= 0.01f) continue;
            float size = (0.62f + 0.30f * own) * tall;
            pose.pushPose();
            pose.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            pose.mulPose(Axis.YP.rotationDegrees(i * 360f / n + own * 30));
            pose.translate(0, (up - 1) * size, -wide - 0.16f * size);                                // its palm is towards +Z, and so is whom it wants
            pose.mulPose(Axis.XP.rotationDegrees(10 + 5 * Mth.sin(time * 0.22f + i * 2)));
            pose.mulPose(Axis.ZP.rotationDegrees(4 * Mth.sin(time * 0.31f + i)));
            pose.scale(size, size, size);
            pose.translate(-0.5f, 0, -0.5f);
            draw(HAND, pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        buffers.endBatch();
    }

    /** What the one who looks sees: the mirror before their face, and then the dark in it. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        var strings = mc.player.getEffect(ArtifactItems.PUPPET_STRINGS);
        if (strings != null) {                                                                        // the world goes grey, and narrow
            GuiGraphics g = event.getGuiGraphics();
            int grey = (0x38 + 0x30 * Math.min(2, strings.getAmplifier())) << 24, w = g.guiWidth(), h = g.guiHeight();
            g.fill(0, 0, w, h, grey | 0x26262a);
            g.fillGradient(0, 0, w, h / 3, 0xa0101014, 0x00101014);
            g.fillGradient(0, h - h / 3, w, h, 0x00101014, 0xa0180408);
        }
        if (ArtifactFx.CLIENT.isEmpty()) return;
        for (ArtifactFx.Shown s : ArtifactFx.CLIENT.values()) {
            if (s.kind() != ArtifactFx.Kind.GLANCE || !s.others().contains(mc.player.getId())) continue;
            float t = (mc.level.getGameTime() - s.since() + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / 34f;
            if (t < 0 || t > 1) continue;
            GuiGraphics g = event.getGuiGraphics();
            int w = g.guiWidth(), h = g.guiHeight();
            float in = Mth.clamp(t / 0.18f, 0, 1), out = Mth.clamp((1 - t) / 0.28f, 0, 1);
            int dark = (int) (0xd8 * in * out) << 24;
            g.fillGradient(0, 0, w, h, dark | 0x05060a, dark | 0x180305);
            if (t < 0.78f) {
                float size = h / 16f * (0.55f + 1.5f * t * t + 0.35f * in);
                g.pose().pushPose();
                g.pose().translate(w / 2f, h / 2f, 200);
                g.pose().scale(size, size, 1);
                g.renderItem(new ItemStack(ArtifactItems.SPIRIT_MIRROR.get()), -8, -8);
                g.pose().popPose();
            } else if (t < 0.86f) g.fill(0, 0, w, h, 0x50c8d2e0);                                    // the glass, gone through
            return;
        }
    }
}
