package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.lostcontrol.LostControlEntity;
import com.mcslop.tensuralotm.lostcontrol.Mutation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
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
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.Random;

/**
 * The shapes of Mutation, drawn over the victim's own body: the heap of eyes (Old Neil), the beast, the worms, the bloom
 * and the hollow one. Everything is made of three kinds of parts: lumps in a heap, strands of joints, and eyes.
 */
final class LostVariants {
    private static final ModelLayerLocation PARTS = new ModelLayerLocation(TensuraLotm.id("lost_control"), "variants");
    private static final ModelLayerLocation EYE_LAYER = new ModelLayerLocation(TensuraLotm.id("lost_control"), "one_eye");
    private static final ResourceLocation FLESH = TensuraLotm.id("textures/entity/lost_control/flesh.png");
    private static final ResourceLocation EYE = TensuraLotm.id("textures/entity/lost_control/eye.png");

    private static final int STRANDS = 12, JOINTS = 6, LUMPS = 34, SPIKES = 7, PETALS = 8;
    private static final float JOINT = 4.5f;
    /** Old Neil's heap: centre and half axes, in model units (24 is the ground, 0 a player's neck). */
    private static final float HEAP_Y = 17f, HEAP_W = 14.5f, HEAP_H = 9.5f, HEAP_D = 12.5f;
    private static final int HEAP_EYES = 26;

    /** Where each lump and eye of the heap sits: direction from its centre, and a size. */
    private static final float[][] LUMP = new float[LUMPS][], GAZE = new float[HEAP_EYES][];

    static {
        Random random = new Random(1349);
        for (int i = 0; i < LUMPS; i++) LUMP[i] = spot(i, LUMPS, -0.75f, 1f, 0.75f + random.nextFloat() * 0.5f, random);
        for (int i = 0; i < HEAP_EYES; i++) GAZE[i] = spot(i, HEAP_EYES, -0.5f, 0.85f, 0.7f + random.nextFloat() * random.nextFloat() * 1.9f, random);
    }

    /** Spread evenly over a sphere between two heights (up is negative y in a model): {x, y, z, size, own phase}. */
    private static float[] spot(int i, int of, float low, float high, float size, Random random) {
        float up = Mth.lerp((i + 0.5f) / of, low, high);
        float around = i * 2.39996f + random.nextFloat() * 0.35f, flat = Mth.sqrt(1 - up * up);
        return new float[]{Mth.sin(around) * flat, -up, -Mth.cos(around) * flat, size, random.nextFloat() * Mth.TWO_PI};
    }

    private final ModelPart lump, jaw, petal, claw, eye;
    private final ModelPart[] strands = new ModelPart[STRANDS], spikes = new ModelPart[SPIKES];
    private final ModelPart[][] joints = new ModelPart[STRANDS][JOINTS];

    LostVariants(EntityRendererProvider.Context context) {
        ModelPart root = context.bakeLayer(PARTS);
        lump = root.getChild("lump");
        jaw = root.getChild("jaw");
        petal = root.getChild("petal");
        claw = root.getChild("claw");
        eye = context.bakeLayer(EYE_LAYER).getChild("eye");
        for (int i = 0; i < SPIKES; i++) spikes[i] = root.getChild("spike" + i);
        for (int i = 0; i < STRANDS; i++) {
            ModelPart at = strands[i] = root.getChild("strand" + i);
            for (int j = 0; j < JOINTS; j++) at = joints[i][j] = at.getChild("joint");
        }
    }

    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(PARTS, LostVariants::parts);
        event.registerLayerDefinition(EYE_LAYER, () -> {
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("eye", CubeListBuilder.create().texOffs(0, 0).addBox(-1.5f, -1.5f, -0.5f, 3, 3, 1), PartPose.ZERO);
            return LayerDefinition.create(mesh, 8, 4);
        });
    }

    private static LayerDefinition parts() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("lump", CubeListBuilder.create().texOffs(0, 0).addBox(-5, -5, -5, 10, 10, 10), PartPose.ZERO);
        root.addOrReplaceChild("petal", CubeListBuilder.create()
                .texOffs(4, 4).addBox(-2.5f, -9f, -0.4f, 5, 9, 0.8f)
                .texOffs(8, 20).addBox(-1.5f, -11f, -0.4f, 3, 2, 0.8f), PartPose.ZERO);
        root.addOrReplaceChild("claw", CubeListBuilder.create().texOffs(48, 8).addBox(-0.6f, 0, -0.6f, 1.2f, 5f, 1.2f), PartPose.ZERO);
        PartDefinition jaw = root.addOrReplaceChild("jaw", CubeListBuilder.create()
                .texOffs(0, 20).addBox(-3.2f, 0, -8f, 6.4f, 2.2f, 8f), PartPose.ZERO);
        for (int i = 0; i < 6; i++) {
            jaw.addOrReplaceChild("tooth" + i, CubeListBuilder.create().texOffs(50, 50).addBox(-0.4f, -2.2f, -0.4f, 0.8f, 2.4f, 0.8f),
                    PartPose.offsetAndRotation(i < 3 ? -2.7f : 2.7f, 0, -7.4f + (i % 3) * 2.4f, 0, 0, i < 3 ? -0.12f : 0.12f));
        }
        for (int i = 0; i < SPIKES; i++) {
            float size = 1f - Math.abs(i - 2) * 0.13f;
            root.addOrReplaceChild("spike" + i, CubeListBuilder.create()
                    .texOffs(i * 6, 34).addBox(-1.1f * size, -3.5f * size, -1.1f * size, 2.2f * size, 4f * size, 2.2f * size)
                    .texOffs(i * 6, 44).addBox(-0.6f * size, -7.5f * size, -0.6f * size, 1.2f * size, 4.2f * size, 1.2f * size), PartPose.ZERO);
        }
        for (int i = 0; i < STRANDS; i++) {
            PartDefinition at = root.addOrReplaceChild("strand" + i, CubeListBuilder.create(), PartPose.ZERO);
            for (int j = 0; j < JOINTS; j++) {
                float w = 2.6f - j * 0.38f;
                at = at.addOrReplaceChild("joint", CubeListBuilder.create().texOffs(i * 5, j * 8)
                        .addBox(-w / 2, -0.4f, -w / 2, w, JOINT + 0.8f, w), PartPose.offset(0, j == 0 ? 0 : JOINT, 0));
            }
        }
        return LayerDefinition.create(mesh, 64, 64);
    }

    // ---- how the body itself stands ---------------------------------------------------------------------------------
    /** After the ordinary pose of a lost one: moves the victim's own limbs to where this shape has them. */
    static void pose(PlayerModel<LostControlEntity> m, LostControlEntity e, float walk, float walkAmount, float age, float lash, float shriek, float own) {
        float grown = LostControlRenderer.grown(e, age - e.tickCount);
        m.setAllVisible(true);
        // one model serves them all, and vanilla never puts these back
        m.head.x = m.head.z = m.body.x = m.body.z = 0;
        m.rightLeg.x = -1.9f;
        m.leftLeg.x = 1.9f;
        scale(m.leftArm, 1);
        scale(m.rightArm, 1);
        float sway = Mth.sin(age * 0.09f);
        switch (e.mutation()) {
            case EYES -> {
                // sunk into the heap to the hips, arms held out for help
                legs(m, grown < 0.6f);
                shift(m, -6f * grown, 0.5f * grown);
                m.body.xRot = 0.28f + sway * 0.06f;
                m.body.zRot = sway * 0.05f;
                m.head.xRot = Mth.lerp(shriek, m.head.xRot * 0.4f + 0.25f, -0.9f);
                m.rightArm.xRot = -1.15f + sway * 0.16f - own * 0.6f;
                m.leftArm.xRot = -0.9f - sway * 0.2f - own * 0.8f;
                m.rightArm.zRot = 0.2f + shriek * 0.6f;
                m.leftArm.zRot = -0.2f - shriek * 0.6f;
            }
            case BEAST -> {
                float run = Math.min(1f, walkAmount * 1.4f), step = walk * 0.75f, crouch = own * 2.5f;
                m.body.xRot = Mth.lerp(grown, 0.5f, 1.42f);
                m.body.zRot = 0;
                m.body.y = Mth.lerp(grown, m.body.y, 10.5f + crouch);
                m.body.z = -6f * grown;
                m.head.y = Mth.lerp(grown, m.head.y, 10.5f + crouch);
                m.head.z = -7f * grown;
                m.head.xRot = m.head.xRot * 0.5f + 0.15f - shriek * 0.9f;
                for (ModelPart arm : new ModelPart[]{m.rightArm, m.leftArm}) {
                    float side = arm == m.rightArm ? -1 : 1;
                    arm.x = side * 5.6f;
                    arm.y = Mth.lerp(grown, arm.y, 13f + crouch);
                    arm.z = -5f * grown;
                    arm.xRot = Mth.lerp(grown, arm.xRot, Mth.cos(step + (side > 0 ? 0.5f : 0)) * run * 1.1f - 0.1f - lash * (side < 0 ? 1.9f : 0.3f));
                    arm.zRot = -side * 0.14f;
                    arm.yRot = 0;
                }
                for (ModelPart leg : new ModelPart[]{m.rightLeg, m.leftLeg}) {
                    float side = leg == m.rightLeg ? -1 : 1;
                    leg.x = side * 2.6f;
                    leg.y = 12f;
                    leg.z = Mth.lerp(grown, leg.z, 6f);
                    leg.xRot = -Mth.cos(step + (side > 0 ? 0.5f : 0)) * run * 1.1f + 0.12f;
                }
            }
            case WORMS -> {
                // no legs any more, and the left arm is worms
                legs(m, grown < 0.6f);
                m.leftArm.visible = m.leftSleeve.visible = grown < 0.5f;
                shift(m, -2.5f * grown + sway * 0.8f, 0);
                m.body.xRot = 0.2f;
                m.rightArm.xRot = Mth.lerp(Math.max(lash, own), -0.5f + sway * 0.2f, -1.8f);
            }
            case BLOOM -> {
                shift(m, -grown, 0);
                m.body.xRot = 0.1f + sway * 0.04f;
                m.head.xRot = -0.35f - shriek * 0.6f;                  // the face turned to the light
                m.head.zRot = sway * 0.12f;
                m.rightArm.xRot = Mth.lerp(lash, -0.3f + sway * 0.1f, -2.2f);
                m.rightArm.zRot = 0.75f + own * 0.8f + sway * 0.08f;
                m.leftArm.xRot = -0.3f - sway * 0.1f;
                m.leftArm.zRot = -0.75f - own * 0.8f + sway * 0.08f;
            }
            case HOLLOW -> {
                legs(m, grown < 0.6f);
                shift(m, -4f * grown + sway * 1.2f, 0);
                m.body.xRot = 0.12f;
                m.head.xRot = 0.55f - shriek * 1.5f;                   // the hair hangs over the face
                m.head.zRot = 0.2f + sway * 0.1f;
                scale(m.rightArm, 1f - 0.18f * grown);
                scale(m.leftArm, 1f - 0.18f * grown);
                m.rightArm.yScale = m.leftArm.yScale = 1f + 0.55f * grown;
                m.rightArm.xRot = Mth.lerp(lash, -0.45f - sway * 0.12f, -2.0f);
                m.leftArm.xRot = Mth.lerp(lash, -0.45f + sway * 0.12f, -1.9f);
                m.rightArm.zRot = 0.1f + own * 0.8f;
                m.leftArm.zRot = -0.1f - own * 0.8f;
            }
            default -> {
                return;
            }
        }
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    private static void legs(PlayerModel<?> m, boolean seen) {
        m.rightLeg.visible = m.leftLeg.visible = m.rightPants.visible = m.leftPants.visible = seen;
    }

    private static void shift(PlayerModel<?> m, float y, float z) {
        for (ModelPart p : new ModelPart[]{m.head, m.body, m.rightArm, m.leftArm}) {
            p.y += y;
            p.z += z;
        }
    }

    // ---- what is drawn over it --------------------------------------------------------------------------------------
    /** Everything one draw call needs. */
    private record Ink(PoseStack pose, MultiBufferSource buffers, int light, int overlay, float age, float grown, boolean wild) {
        void flesh(ModelPart part, int color) {
            part.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(FLESH)), light, overlay, color);
        }
    }

    void render(PlayerModel<LostControlEntity> body, LostControlEntity e, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                float walk, float age, float grown, float lash, float shriek, float own) {
        Ink ink = new Ink(pose, buffers, light, overlay, age, grown, e.frenzied());
        switch (e.mutation()) {
            case EYES -> heap(ink, e.color(), own, shriek);
            case BEAST -> beast(ink, body, e.color(), lash, shriek, own, walk);
            case WORMS -> worms(ink, body, e.color(), lash, own);
            case BLOOM -> bloom(ink, body, e.color(), lash, own);
            case HOLLOW -> hollow(ink, body, e.color(), lash, own);
            default -> {}
        }
    }

    /** The heap breathes, every lump for itself, and all its eyes look for you. While it stares they are wide open. */
    private void heap(Ink ink, int color, float stare, float shriek) {
        int flesh = mix(0xB9585F, color, 0.2f), dark = mix(0x7E3540, color, 0.25f);
        for (int i = 0; i < LUMPS; i++) {
            float[] l = LUMP[i];
            float breath = 1f + 0.05f * Mth.sin(ink.age * (ink.wild ? 0.3f : 0.11f) + l[4]) + shriek * 0.1f;
            float size = l[3] * ink.grown * breath;
            lump.setPos(l[0] * HEAP_W * 0.68f * ink.grown, 24f - (24f - HEAP_Y - l[1] * HEAP_H * 0.6f) * ink.grown, l[2] * HEAP_D * 0.68f * ink.grown);
            lump.setRotation(l[4] + 0.04f * Mth.sin(ink.age * 0.07f + i), l[4] * 1.7f, l[4] * 0.6f);
            lump.xScale = size * 1.1f;
            lump.yScale = size * 0.9f;
            lump.zScale = size;
            ink.flesh(lump, i % 3 == 0 ? dark : i % 5 == 0 ? mix(flesh, 0xFFC9BE, 0.35f) : flesh);
        }
        // it drips over the ground and feels its way forward
        for (int i = 0; i < 8; i++) {
            float around = i * Mth.TWO_PI / 8 + 0.2f;
            strand(i, Mth.sin(around) * HEAP_W * 0.82f, 21.5f, -Mth.cos(around) * HEAP_D * 0.82f, 1.25f * ink.grown);
            strands[i].yRot = -around;
            strands[i].xRot = -1.35f;
            for (int j = 0; j < JOINTS; j++) {
                joints[i][j].xRot = j == 0 ? 0 : j == 1 ? -0.1f : 0.07f * Mth.sin(ink.age * 0.1f + i * 2 - j);
                joints[i][j].zRot = 0.22f * Mth.sin(ink.age * 0.08f + i * 1.4f - j * 0.8f);
            }
            ink.flesh(strands[i], i % 2 == 0 ? flesh : dark);
        }
        float open = 1f + 0.35f * stare;
        int shine = stare > 0.02f ? mix(0xFFFFFF, color, 0.35f - 0.35f * stare) : ink.wild ? 0xFFFF6A5A : 0xFFF4E9E0;
        for (int i = 0; i < HEAP_EYES; i++) {
            float[] g = GAZE[i];
            // the eyes never agree on where to look
            float drift = 0.14f * Mth.sin(ink.age * 0.045f + g[4] * 3);
            float blink = stare > 0.02f || Mth.sin(ink.age * 0.06f + g[4] * 5) < 0.95f ? 1f : 0.1f;
            eye(ink, g[0] * HEAP_W * 1.02f * ink.grown, 24f - (24f - HEAP_Y - g[1] * HEAP_H * 1.03f) * ink.grown, g[2] * HEAP_D * 1.02f * ink.grown,
                    (float) Math.atan2(-g[0], -g[2]) + drift, (float) Math.asin(g[1]) * -0.8f, g[3] * 1.35f * open, blink, shine);
        }
    }

    private void beast(Ink ink, PlayerModel<?> body, int color, float lash, float shriek, float own, float walk) {
        int flesh = mix(0xA9544C, color, 0.3f), bone = mix(0xE8D8C4, color, 0.12f);
        ink.pose.pushPose();
        body.body.translateAndRotate(ink.pose);                       // y runs along its back now, +z is up
        for (int i = 0; i < 5; i++) {
            float breath = 1f + 0.03f * Mth.sin(ink.age * 0.16f + i);
            lump.setPos((i % 2 == 0 ? -1 : 1) * 1.4f, 0.5f + i * 2.9f, 1.6f + (i < 2 ? 1.3f : 0));
            lump.setRotation(0.4f * i, 0.3f + i, 0.2f * i);
            float size = (i < 2 ? 1.02f : 0.82f - i * 0.04f) * ink.grown * breath;
            lump.xScale = size * 1.05f;
            lump.yScale = size * 0.85f;
            lump.zScale = size * 0.75f;
            ink.flesh(lump, i % 2 == 0 ? flesh : mix(flesh, 0x401418, 0.3f));
        }
        for (int i = 0; i < SPIKES; i++) {
            spikes[i].setPos((i % 2 == 0 ? -0.7f : 0.7f), -1.5f + i * 2.2f, 5.4f - Math.abs(i - 1.5f) * 0.45f);
            spikes[i].setRotation(-Mth.HALF_PI - 0.45f - shriek * 0.4f, 0, (i % 2 == 0 ? 0.18f : -0.18f));
            scale(spikes[i], ink.grown * 1.1f);
            ink.flesh(spikes[i], bone);
        }
        strand(0, 0, 12, 1, 1.3f * ink.grown);                        // a tail
        strands[0].xRot = 0.25f + 0.1f * Mth.sin(ink.age * 0.1f);
        for (int j = 0; j < JOINTS; j++) {
            joints[0][j].xRot = 0.1f + (j == 0 ? 0 : 0.05f * Mth.sin(ink.age * 0.12f - j));
            joints[0][j].zRot = 0.2f * Mth.sin(ink.age * 0.14f + walk * 0.4f - j * 0.7f);
        }
        ink.flesh(strands[0], flesh);
        ink.pose.popPose();

        ink.pose.pushPose();
        body.head.translateAndRotate(ink.pose);
        lump.setPos(0, -3.5f, 2.2f);
        lump.setRotation(0.2f, 0.5f, 0);
        scale(lump, 0.82f * ink.grown);
        ink.flesh(lump, flesh);
        // the mouth has torn open and goes on past the face
        jaw.setPos(0, -0.6f, -1.2f);
        jaw.setRotation(0.28f + 0.1f * Mth.sin(ink.age * 0.2f) + 0.7f * Math.max(shriek, Math.max(lash, own)), 0, 0);
        scale(jaw, 1.1f * ink.grown);
        ink.flesh(jaw, flesh);
        jaw.setPos(0, -2.8f, -1.2f);
        jaw.setRotation(-0.08f, 0, Mth.PI);
        scale(jaw, 0.98f * ink.grown);
        ink.flesh(jaw, flesh);
        for (int i = 0; i < 4; i++) {
            eye(ink, (i % 2 == 0 ? -1 : 1) * (2.1f + i / 2 * 1.1f), -6.2f - i / 2 * 1.5f, -4.4f + i / 2 * 0.9f, 0, 0,
                    0.75f - i / 2 * 0.2f, 1, ink.wild ? 0xFFFF4A3A : 0xFFFFD080);
        }
        ink.pose.popPose();

        for (ModelPart limb : new ModelPart[]{body.rightArm, body.leftArm}) {
            ink.pose.pushPose();
            limb.translateAndRotate(ink.pose);
            lump.setPos(limb == body.rightArm ? -1 : 1, 0.5f, 0.5f);
            lump.setRotation(0.3f, 0.6f, 0.2f);
            scale(lump, 0.66f * ink.grown);
            ink.flesh(lump, flesh);
            for (int i = 0; i < 4; i++) {
                claw.setPos(-2.6f + i * 1.5f + (limb == body.rightArm ? -0.5f : 0.8f), 8.6f, -1.6f);
                claw.setRotation(-1.15f, 0, 0);
                scale(claw, 1.1f * ink.grown);
                ink.flesh(claw, bone);
            }
            ink.pose.popPose();
        }
    }

    private void worms(Ink ink, PlayerModel<?> body, int color, float lash, float own) {
        int pale = mix(0xD9C7CF, color, 0.28f), pink = mix(0xB98794, color, 0.4f);
        float speed = ink.wild ? 0.3f : 0.17f;
        ink.pose.pushPose();
        body.body.translateAndRotate(ink.pose);
        lump.setPos(0, 11.5f, 0);
        lump.setRotation(0.4f, ink.age * 0.01f, 0.3f);
        scale(lump, 0.85f * ink.grown);
        ink.flesh(lump, pink);
        for (int i = 0; i < 8; i++) {                                 // what it stands on
            float around = i * Mth.TWO_PI / 8;
            strand(i, Mth.sin(around) * 3.1f, 11f, -Mth.cos(around) * 2.1f, 0.95f * ink.grown);
            strands[i].yRot = -around;
            strands[i].xRot = -0.32f;
            for (int j = 0; j < JOINTS; j++) {
                joints[i][j].xRot = j == 0 ? 0 : (j > 2 ? -0.28f : 0.16f) + 0.26f * Mth.sin(ink.age * speed + i * 1.9f - j * 1.1f);
                joints[i][j].zRot = 0.25f * Mth.cos(ink.age * speed * 0.8f + i - j);
            }
            ink.flesh(strands[i], i % 2 == 0 ? pale : pink);
        }
        ink.pose.popPose();

        ink.pose.pushPose();                                          // the left arm, and it can reach
        body.leftArm.translateAndRotate(ink.pose);
        float reach = Math.max(lash, own);
        for (int i = 8; i < 11; i++) {
            strand(i, 0.5f + (i - 9) * 1.1f, 0, (i % 2) * 1.2f - 0.6f, (1.1f + reach * 0.75f) * ink.grown);
            strands[i].xRot = -reach * 0.9f;
            for (int j = 0; j < JOINTS; j++) {
                joints[i][j].xRot = (0.1f + 0.3f * Mth.sin(ink.age * speed + i * 2.2f - j)) * (1 - reach * 0.8f);
                joints[i][j].zRot = 0.2f * Mth.cos(ink.age * speed + i - j * 0.8f) * (1 - reach * 0.8f);
            }
            ink.flesh(strands[i], i == 9 ? pink : pale);
        }
        ink.pose.popPose();

        ink.pose.pushPose();                                          // and half of the face
        body.head.translateAndRotate(ink.pose);
        for (int i = 0; i < 7; i++) {
            strand(i, -3f + (i % 3) * 2.6f, -6.5f + (i / 3) * 2.4f, -3.9f, 0.42f * ink.grown);
            strands[i].xRot = -1.1f;
            for (int j = 0; j < JOINTS; j++) {
                joints[i][j].xRot = 0.22f + 0.35f * Mth.sin(ink.age * speed * 1.3f + i * 2.6f - j * 1.2f);
                joints[i][j].zRot = 0.3f * Mth.cos(ink.age * speed + i * 1.7f - j);
            }
            ink.flesh(strands[i], i % 2 == 0 ? pink : pale);
        }
        ink.pose.popPose();
    }

    private void bloom(Ink ink, PlayerModel<?> body, int color, float lash, float own) {
        int bark = mix(0x5C6B3C, color, 0.15f), leaf = mix(0x9C3B4C, color, 0.45f), pale = mix(0xE9B7B0, color, 0.3f);
        // roots, out over the ground while they hunt
        for (int i = 0; i < 7; i++) {
            float around = i * Mth.TWO_PI / 7 + 0.4f;
            strand(i, Mth.sin(around) * 2.5f, 20f, -Mth.cos(around) * 2.5f, (1.05f + own * 0.8f) * ink.grown);
            strands[i].yRot = -around;
            strands[i].xRot = -0.75f;
            for (int j = 0; j < JOINTS; j++) {
                joints[i][j].xRot = j == 0 ? 0 : j < 3 ? -0.36f : 0.06f;
                joints[i][j].zRot = 0.16f * Mth.sin(ink.age * 0.06f + i * 2.3f - j);
            }
            ink.flesh(strands[i], bark);
        }
        ink.pose.pushPose();
        body.body.translateAndRotate(ink.pose);
        for (int i = 0; i < 6; i++) {
            lump.setPos((i % 2 == 0 ? -1 : 1) * (1.6f + i * 0.35f), 1.5f + i * 1.9f, i % 3 == 0 ? -1.6f : 2.4f);
            lump.setRotation(i, i * 0.7f, 0.3f * i);
            scale(lump, (0.46f + (i % 3) * 0.1f) * ink.grown * (1 + 0.04f * Mth.sin(ink.age * 0.12f + i)));
            ink.flesh(lump, i % 2 == 0 ? bark : leaf);
        }
        for (int i = 7; i < 11; i++) {                                // branches
            float side = i % 2 == 0 ? 1 : -1, row = (i - 7) / 2;
            strand(i, side * 2.5f, 1.5f + row * 3, 2.2f, (1.2f - row * 0.2f) * ink.grown);
            strands[i].xRot = 2.7f + lash * 0.8f;
            strands[i].zRot = -side * (0.5f + row * 0.4f);
            for (int j = 0; j < JOINTS; j++) {
                joints[i][j].xRot = j == 0 ? 0 : 0.08f * Mth.sin(ink.age * 0.07f + i - j);
                joints[i][j].zRot = j == 0 ? 0 : side * (j % 2 == 0 ? 0.42f : -0.2f);
            }
            ink.flesh(strands[i], bark);
        }
        eye(ink, 0, 4.6f, -2.8f, 0, 0, 1.7f, Mth.sin(ink.age * 0.05f) > 0.96f ? 0.1f : 1, ink.wild ? 0xFFFF5A4A : mix(0xFFF6D0, color, 0.25f));
        ink.pose.popPose();

        ink.pose.pushPose();
        body.head.translateAndRotate(ink.pose);
        float open = 0.7f + 0.12f * Mth.sin(ink.age * 0.05f) + own * 0.5f;
        petal.setPos(0, 0, 0);
        petal.setRotation(0, 0, 0);
        for (int ring = 0; ring < 2; ring++) {
            float size = (1.45f - ring * 0.35f) * ink.grown;
            scale(petal, size);
            for (int i = 0; i < PETALS; i++) {
                ink.pose.pushPose();
                ink.pose.translate(0, -4.5f / 16, (3.4f - ring * 1.8f) / 16);
                ink.pose.mulPose(Axis.ZP.rotation((i + ring * 0.5f) * Mth.TWO_PI / PETALS));
                ink.pose.translate(0, -0.12f * size, 0);
                ink.pose.mulPose(Axis.XP.rotation(-0.2f + (1 - open) * 1.1f));
                ink.flesh(petal, ring == 0 ? leaf : pale);
                ink.pose.popPose();
            }
        }
        ink.pose.popPose();
    }

    private void hollow(Ink ink, PlayerModel<?> body, int color, float lash, float own) {
        int hair = mix(0x17131C, color, 0.14f), cloth = mix(0x2A2430, color, 0.2f);
        ink.pose.pushPose();
        body.head.translateAndRotate(ink.pose);
        for (int i = 0; i < STRANDS; i++) {                           // over the face, and to the ground behind
            float around = i * Mth.TWO_PI / STRANDS, sx = Mth.sin(around), sz = -Mth.cos(around);
            strand(i, sx * 3.7f, -7.6f, sz * 3.7f, (sz < -0.8f ? 0.75f : 1.35f) * ink.grown);
            strands[i].yRot = -around;
            strands[i].xRot = -0.2f - own * 1.1f;
            for (int j = 0; j < JOINTS; j++) {
                joints[i][j].xRot = (j == 0 ? -0.12f : j == 1 ? 0.2f : 0) + 0.07f * Mth.sin(ink.age * 0.08f + i * 0.9f - j * 0.8f) - lash * 0.12f;
                joints[i][j].zRot = 0.07f * Mth.cos(ink.age * 0.07f + i * 1.3f - j * 0.7f);
            }
            ink.flesh(strands[i], hair);
        }
        lump.setPos(0, -5.2f, 0.6f);
        lump.setRotation(0, 0, 0);
        scale(lump, 0.89f * ink.grown);
        ink.flesh(lump, hair);
        int glow = ink.wild ? 0xFFFF5040 : mix(0xF2F6FF, color, 0.2f);
        eye(ink, -2f, -3.4f, -5.1f, 0, 0, 0.6f, 1, glow);
        eye(ink, 2f, -3.4f, -5.1f, 0, 0, 0.6f, 1, glow);
        ink.pose.popPose();

        ink.pose.pushPose();
        body.body.translateAndRotate(ink.pose);
        for (int i = 0; i < 10; i++) {                                // nothing but rags below the waist
            float around = i * Mth.TWO_PI / 10;
            strand(i, Mth.sin(around) * 3.6f, 9.5f, -Mth.cos(around) * 1.9f, 0.85f * ink.grown);
            strands[i].yRot = -around;
            strands[i].xRot = -0.1f;
            for (int j = 0; j < JOINTS; j++) {
                joints[i][j].xRot = 0.05f + 0.1f * Mth.sin(ink.age * 0.11f + i * 1.7f - j * 0.9f);
                joints[i][j].zRot = 0.08f * Mth.cos(ink.age * 0.09f + i - j);
            }
            ink.flesh(strands[i], i % 2 == 0 ? cloth : hair);
        }
        ink.pose.popPose();

        for (ModelPart arm : new ModelPart[]{body.rightArm, body.leftArm}) {
            ink.pose.pushPose();
            arm.translateAndRotate(ink.pose);
            for (int i = 0; i < 4; i++) {
                claw.setPos(-1.9f + i * 1.25f + (arm == body.rightArm ? -0.9f : 0.9f), 9.4f, -0.8f + (i % 3 == 0 ? 0.5f : 0));
                claw.setRotation(-0.2f, 0, (1.5f - i) * 0.1f);
                scale(claw, ink.grown);
                ink.flesh(claw, cloth);
            }
            ink.pose.popPose();
        }
    }

    // ---- helpers ----------------------------------------------------------------------------------------------------
    private void strand(int i, float x, float y, float z, float size) {
        strands[i].setPos(x, y, z);
        strands[i].setRotation(0, 0, 0);
        scale(strands[i], size);
    }

    private static void scale(ModelPart p, float size) {
        p.xScale = p.yScale = p.zScale = size;
    }

    private void eye(Ink ink, float x, float y, float z, float yaw, float pitch, float size, float blink, int color) {
        eye.setPos(x, y, z);
        eye.setRotation(pitch, yaw, 0);
        eye.xScale = eye.zScale = size * ink.grown;
        eye.yScale = size * ink.grown * blink;
        eye.render(ink.pose, ink.buffers.getBuffer(RenderType.eyes(EYE)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFF000000 | color);
    }

    static int mix(int a, int b, float t) {
        return 0xFF000000 | (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255) << 8
                | (int) Mth.lerp(t, a & 255, b & 255);
    }
}
