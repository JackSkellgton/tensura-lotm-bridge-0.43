package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.lostcontrol.LostControl;
import com.mcslop.tensuralotm.lostcontrol.LostControlEntity;
import com.mcslop.tensuralotm.lostcontrol.Mutation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.jakob.lotm.rewards.ContestRewards;
import de.jakob.lotm.util.shapeShifting.PlayerSkinData;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.jetbrains.annotations.NotNull;

/**
 * The twisted body of a Beyonder who lost control: the skin they had, hunched and shaking, one arm swollen into claws,
 * limbs of flesh out of the back (more of them the higher the Sequence) and eyes where none belong. Their pathway's
 * colour runs through it. A demigod's creature form is drawn by LOTMCraft, which takes over from the render event.
 */
public final class LostControlRenderer extends MobRenderer<LostControlEntity, LostControlRenderer.Body> {
    private static final ModelLayerLocation GROWTHS = new ModelLayerLocation(TensuraLotm.id("lost_control"), "growths");
    private static final ModelLayerLocation EYES = new ModelLayerLocation(TensuraLotm.id("lost_control"), "eyes");
    private static final ResourceLocation FLESH = TensuraLotm.id("textures/entity/lost_control/flesh.png");
    private static final ResourceLocation VEINS = TensuraLotm.id("textures/entity/lost_control/veins.png");
    private static final ResourceLocation EYE = TensuraLotm.id("textures/entity/lost_control/eye.png");
    private static final ResourceLocation FACELESS = TensuraLotm.id("textures/entity/lost_control/faceless.png");

    private static final int LIMBS = 6, JOINTS = 5;
    private static final float JOINT_LENGTH = 5f;

    private static LostVariants variants;
    private final Body wide, slim;

    public LostControlRenderer(EntityRendererProvider.Context context) {
        super(context, new Body(context.bakeLayer(ModelLayers.PLAYER), false), 0.6f);
        variants = new LostVariants(context);
        wide = model;
        slim = new Body(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new Corruption(this, context.bakeLayer(GROWTHS), context.bakeLayer(EYES)));
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(LostControl.LOST_CONTROL.get(), LostControlRenderer::new);
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(GROWTHS, LostControlRenderer::growths);
        event.registerLayerDefinition(EYES, LostControlRenderer::eyes);
        LostVariants.registerLayers(event);
    }

    @Override
    public void render(@NotNull LostControlEntity e, float yaw, float partialTick, @NotNull PoseStack pose, @NotNull MultiBufferSource buffers, int light) {
        boolean thin = e.getTargetPlayerUUID().map(PlayerSkinData::isSlimModel).orElseGet(() -> ContestRewards.isSlimSkin(e.getSkinName()));
        model = thin ? slim : wide;
        super.render(e, yaw, partialTick, pose, buffers, light);
    }

    /** How much of the shape is there: it swells as the body rises, and withers as it dies. */
    static float grown(LostControlEntity e, float partialTick) {
        float grown = smooth(Mth.clamp((e.rise(partialTick) - 0.15f) / 0.85f, 0f, 1f));
        return e.deathTime > 0 ? grown * Mth.clamp(1f - (e.deathTime + partialTick) / 20f, 0f, 1f) : grown;
    }

    /** The attack of its shape, risen fast, held, and let go: 0 to 1. */
    private static float own(LostControlEntity e, float partialTick) {
        float t = (e.tickCount + partialTick - e.ownStart) / e.ownLength();
        return t <= 0 || t >= 1 ? 0f : smooth(Math.min(1f, Math.min(t / 0.25f, (1 - t) / 0.2f)));
    }

    /** It gets up off the ground, shaking. */
    @Override
    protected void setupRotations(@NotNull LostControlEntity e, @NotNull PoseStack pose, float bob, float bodyYaw, float partialTick, float scale) {
        float rise = e.rise(partialTick);
        float shake = e.rising() ? 0.05f * (0.4f + rise) : e.frenzied() ? 0.012f : 0f;
        if (shake > 0) pose.translate(Mth.sin(bob * 3.1f) * shake, 0, Mth.cos(bob * 3.7f) * shake);
        super.setupRotations(e, pose, bob, bodyYaw, partialTick, scale);
        if (rise < 1f) {
            float lying = 1f - smooth(Mth.clamp((rise - 0.25f) / 0.65f, 0f, 1f));
            pose.translate(0, 0.12f * lying, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-88f * lying));
        }
    }

    private static float smooth(float x) {
        return x * x * (3 - 2 * x);
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(LostControlEntity e) {
        var player = e.getTargetPlayerUUID();
        if (player.isPresent()) {
            ResourceLocation cached = PlayerSkinData.getSkinTexture(player.get());
            if (cached != null) return cached;
            PlayerSkinData.fetchAndCacheSkin(player.get());
            return DefaultPlayerSkin.get(player.get()).texture();
        }
        return LostControlEntity.FACELESS.equals(e.getSkinName()) ? FACELESS : e.getSkinTexture();
    }

    /** How far an action that started at this tick has gone, 0 outside of it. */
    private static float action(LostControlEntity e, int start, float partialTick, float length) {
        float t = (e.tickCount + partialTick - start) / length;
        return t <= 0 || t >= 1 ? 0f : Mth.sin(t * Mth.PI);
    }

    // ---- the body ---------------------------------------------------------------------------------------------------
    static final class Body extends PlayerModel<LostControlEntity> {
        Body(ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void setupAnim(@NotNull LostControlEntity e, float walk, float walkAmount, float age, float headYaw, float headPitch) {
            crouching = true;                                            // hunched, the way vanilla hunches a sneaking player
            super.setupAnim(e, walk, walkAmount, age, headYaw, headPitch);
            float partial = age - e.tickCount;
            float shriek = action(e, e.shriekStart, partial, 34), lash = action(e, e.lashStart, partial, 20);
            float twitch = Mth.sin(age * 0.9f) * Mth.sin(age * 0.23f);
            head.zRot = 0.32f + twitch * 0.14f;
            head.yRot += twitch * 0.1f;
            head.xRot = Mth.lerp(shriek, head.xRot + 0.1f, -1.0f);
            // the swollen right arm drags, the left one claws at nothing
            rightArm.xRot = Mth.lerp(lash, rightArm.xRot * 0.5f + 0.15f, -2.4f);
            rightArm.zRot = 0.22f + 0.5f * shriek;
            leftArm.xRot = leftArm.xRot * 0.6f - 0.85f + Mth.sin(age * 0.17f) * 0.18f;
            leftArm.zRot = -0.12f - 0.7f * shriek + twitch * 0.1f;
            body.zRot = 0.06f;
            hat.copyFrom(head);
            jacket.copyFrom(body);
            rightSleeve.copyFrom(rightArm);
            leftSleeve.copyFrom(leftArm);
            LostVariants.pose(this, e, walk, walkAmount, age, lash, shriek, own(e, partial));
        }
    }

    // ---- what grew out of it ----------------------------------------------------------------------------------------
    private static LayerDefinition growths() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition back = root.addOrReplaceChild("back", CubeListBuilder.create(), PartPose.ZERO);
        for (int i = 0; i < LIMBS; i++) {
            float side = (i % 2 == 0 ? 1 : -1);
            PartDefinition at = back.addOrReplaceChild("limb" + i, CubeListBuilder.create(),
                    PartPose.offset(side * (1.5f + (i / 2) * 0.9f), 2f + (i / 2) * 3.2f, 1.5f));
            for (int j = 0; j < JOINTS; j++) {
                float w = 3.1f - j * 0.55f;
                at = at.addOrReplaceChild("joint", CubeListBuilder.create().texOffs(i * 8, j * 9)
                        .addBox(-w / 2, -0.4f, -w / 2, w, JOINT_LENGTH + 0.8f, w), PartPose.offset(0, j == 0 ? 0 : JOINT_LENGTH, 0));
            }
            // the last joint ends in a hook
            at.addOrReplaceChild("hook", CubeListBuilder.create().texOffs(40, 40).addBox(-0.4f, 0, -0.4f, 0.8f, 3.5f, 0.8f),
                    PartPose.offsetAndRotation(0, JOINT_LENGTH, 0, -0.7f, 0, 0));
        }
        root.addOrReplaceChild("lumps", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-6.2f, -1.8f, -1.5f, 5.5f, 5f, 5.5f)
                .texOffs(20, 8).addBox(0.5f, 1.5f, 1.2f, 4f, 5f, 3f)
                .texOffs(10, 30).addBox(-3.5f, 5f, 1.4f, 4f, 4.5f, 2.2f)
                .texOffs(30, 20).addBox(1.2f, 6.5f, -2.8f, 3.2f, 4f, 2f), PartPose.ZERO);
        PartDefinition arm = root.addOrReplaceChild("arm", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-4.4f, -2.6f, -2.8f, 5.6f, 5.5f, 5.6f)
                .texOffs(24, 30).addBox(-3.9f, 3f, -2.5f, 4.8f, 5f, 5f)
                .texOffs(0, 40).addBox(-4.6f, 7.5f, -3f, 6f, 4.6f, 6f), PartPose.ZERO);
        for (int i = 0; i < 4; i++) {
            arm.addOrReplaceChild("claw" + i, CubeListBuilder.create().texOffs(48, 8 * i).addBox(-0.6f, 0, -0.6f, 1.2f, 5.5f, 1.2f),
                    PartPose.offsetAndRotation(-3.9f + i * 1.5f, 11.5f, i == 0 || i == 3 ? -1f : -2.2f, -0.25f, 0, (1.5f - i) * 0.12f));
        }
        root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(12, 12).addBox(1.6f, -8.8f, -3.5f, 3.4f, 5.4f, 5f)
                .texOffs(30, 44).addBox(-1f, -9.6f, -1f, 4f, 2.4f, 4.4f), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    /** Every eye is its own part: {part it sits on, x, y, z, turned by, size}. */
    private static final float[][] EYE_SPOTS = {
            {0, -3.6f, 0.7f, -1.7f, 0, 1.3f}, {0, -5.2f, 2.2f, -1.6f, 0.2f, 0.7f}, {0, 2.8f, 8.4f, -3f, 0, 0.9f},
            {0, -1.5f, 7.2f, 3.8f, Mth.PI, 1f}, {0, 2.6f, 4f, 4.4f, Mth.PI, 0.8f},
            {1, -1.8f, 0.2f, -3f, 0, 1.1f}, {1, -4.2f, 5.2f, 0, Mth.HALF_PI, 0.9f}, {1, -1.4f, 9.6f, -3.2f, 0, 1f},
            {2, 3.6f, -6.4f, -3.7f, 0, 0.9f}, {2, 5.2f, -5.2f, -1f, -Mth.HALF_PI, 1.1f}};

    private static LayerDefinition eyes() {
        MeshDefinition mesh = new MeshDefinition();
        for (int i = 0; i < EYE_SPOTS.length; i++) {
            float[] s = EYE_SPOTS[i];
            mesh.getRoot().addOrReplaceChild("eye" + i, CubeListBuilder.create().texOffs(0, 0).addBox(-1.5f, -1.5f, -0.5f, 3, 3, 1),
                    PartPose.offsetAndRotation(s[1], s[2], s[3], 0, s[4], 0));
        }
        return LayerDefinition.create(mesh, 8, 4);
    }

    private static final class Corruption extends RenderLayer<LostControlEntity, Body> {
        private final ModelPart back, lumps, arm, head;
        private final ModelPart[][] joints = new ModelPart[LIMBS][JOINTS];
        private final ModelPart[] limbs = new ModelPart[LIMBS], eyes = new ModelPart[EYE_SPOTS.length];

        Corruption(RenderLayerParent<LostControlEntity, Body> parent, ModelPart growths, ModelPart eyeRoot) {
            super(parent);
            back = growths.getChild("back");
            lumps = growths.getChild("lumps");
            arm = growths.getChild("arm");
            head = growths.getChild("head");
            for (int i = 0; i < LIMBS; i++) {
                ModelPart at = limbs[i] = back.getChild("limb" + i);
                for (int j = 0; j < JOINTS; j++) at = joints[i][j] = at.getChild("joint");
            }
            for (int i = 0; i < eyes.length; i++) eyes[i] = eyeRoot.getChild("eye" + i);
        }

        @Override
        public void render(@NotNull PoseStack pose, @NotNull MultiBufferSource buffers, int light, @NotNull LostControlEntity e,
                           float walk, float walkAmount, float partialTick, float age, float headYaw, float headPitch) {
            if (e.isInvisible()) return;
            float grown = grown(e, partialTick);
            if (grown <= 0.01f) return;
            Body body = getParentModel();
            int overlay = LivingEntityRenderer.getOverlayCoords(e, 0);
            int flesh = mix(0xC8606A, e.color(), 0.38f);
            float beat = 0.55f + 0.45f * Mth.sin(age * (e.frenzied() ? 0.5f : 0.2f));

            body.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(VEINS)), light, OverlayTexture.NO_OVERLAY,
                    (int) (210 * grown) << 24 | 0x3A0A14);
            body.renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(VEINS)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    dim(e.color(), grown * beat * 0.7f));

            if (e.mutation() != Mutation.LIMBS) {
                variants.render(body, e, pose, buffers, light, overlay, walk, age, grown, action(e, e.lashStart, partialTick, 20),
                        action(e, e.shriekStart, partialTick, 34), own(e, partialTick));
                return;
            }
            pose(e, age, partialTick, grown);
            var solid = buffers.getBuffer(RenderType.entityCutoutNoCull(FLESH));
            swell(lumps, grown, beat);
            swell(arm, grown, beat);
            swell(head, grown, beat);
            pose.pushPose();
            body.body.translateAndRotate(pose);
            back.render(pose, solid, light, overlay, flesh);
            lumps.render(pose, solid, light, overlay, flesh);
            pose.popPose();
            pose.pushPose();
            body.rightArm.translateAndRotate(pose);
            arm.render(pose, solid, light, overlay, flesh);
            pose.popPose();
            pose.pushPose();
            body.head.translateAndRotate(pose);
            head.render(pose, solid, light, overlay, flesh);
            pose.popPose();

            var glow = buffers.getBuffer(RenderType.eyes(EYE));
            int shine = e.frenzied() ? 0xFFFF5A4A : mix(0xFFFFFF, e.color(), 0.25f);
            int count = Math.min(eyes.length, 4 + (9 - e.rank()) * 2);
            for (int i = 0; i < count; i++) {
                int spot = i * 3 % eyes.length;                          // spread over the body, not all on one side first
                float[] s = EYE_SPOTS[spot];
                float blink = Mth.sin(age * 0.07f + spot * 1.9f) > 0.96f ? 0.1f : 1f;
                ModelPart eye = eyes[spot];
                eye.xScale = eye.zScale = s[5] * grown;
                eye.yScale = s[5] * grown * blink;
                pose.pushPose();
                (s[0] == 0 ? body.body : s[0] == 1 ? body.rightArm : body.head).translateAndRotate(pose);
                eye.render(pose, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, shine);
                pose.popPose();
            }
        }

        private void pose(LostControlEntity e, float age, float partialTick, float grown) {
            int count = Math.min(LIMBS, 2 + 9 - e.rank());
            float lash = action(e, e.lashStart, partialTick, 20), shriek = action(e, e.shriekStart, partialTick, 34);
            float speed = e.frenzied() ? 0.2f : 0.11f;
            for (int i = 0; i < LIMBS; i++) {
                ModelPart limb = limbs[i];
                limb.visible = i < count;
                if (!limb.visible) continue;
                float side = i % 2 == 0 ? 1 : -1, row = i / 2;
                limb.xScale = limb.yScale = limb.zScale = grown;
                limb.xRot = 2.35f - row * 0.5f + Mth.sin(age * speed + i * 1.7f) * 0.12f + lash * 0.75f;
                limb.zRot = -side * (0.55f + row * 0.3f + shriek * 0.45f) + Mth.sin(age * speed * 0.7f + i) * 0.1f;
                for (int j = 0; j < JOINTS; j++) {
                    ModelPart joint = joints[i][j];
                    float wave = Mth.sin(age * speed * 1.4f + i * 1.3f - j * 0.75f);
                    joint.xRot = j == 0 ? 0 : 0.3f * wave - 0.2f - lash * 0.14f + shriek * 0.3f;
                    joint.zRot = j == 0 ? 0 : side * (0.1f + 0.16f * Mth.cos(age * speed + i - j * 0.6f));
                }
            }
        }

        private static void swell(ModelPart part, float grown, float beat) {
            part.xScale = part.yScale = part.zScale = (0.25f + 0.75f * grown) * (1f + 0.025f * beat);
        }

        private static int mix(int a, int b, float t) {
            return 0xFF000000 | (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255) << 8
                    | (int) Mth.lerp(t, a & 255, b & 255);
        }

        private static int dim(int c, float f) {
            return 0xFF000000 | (int) ((c >> 16 & 255) * f) << 16 | (int) ((c >> 8 & 255) * f) << 8 | (int) ((c & 255) * f);
        }
    }
}
