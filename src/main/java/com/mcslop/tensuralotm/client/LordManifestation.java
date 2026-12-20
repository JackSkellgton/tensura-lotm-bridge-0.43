package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.link.LordVisuals;
import com.mcslop.tensuralotm.skill.LordOfMysteriesSkill;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.Map;

/**
 * Draws what client side {@link LordVisuals} lists: the bluish-black Door of Light of the Lord of Mysteries.
 *  - MANIFEST (Embodiment of the Sefirah Castle): the castle's own Door (GateModel), at half its size, rises out of the
 *    ground behind the Lord and draws the light in; it sinks away again when the embodiment ends.
 *  - THRONE (the Lord in the Sefirah Castle): a smaller Door stands behind the Lord's seat, four shards drifting by.
 * The Door model (lom_door, glowing) is the one the Lord's mythical form carries in its coat; on the throne it is scaled up.
 */
public final class LordManifestation {
    /** lom_door's half height in blocks at scale 1 (its OBJ spans about -0.18..0.19). */
    private static final float DOOR_HALF = 0.19f;
    /** The manifested Door against the castle's own. */
    private static final float SIZE = 0.5f;
    private static final GateModel GATE = new GateModel("door");

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || LordVisuals.CLIENT.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = mc.level.getGameTime();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        boolean drew = false;
        for (Map.Entry<Integer, LordVisuals.Shown> e : LordVisuals.CLIENT.entrySet()) {
            LordVisuals.Shown shown = e.getValue();
            if (shown.until() < now) {
                LordVisuals.CLIENT.remove(e.getKey());
                continue;
            }
            Entity entity = mc.level.getEntity(e.getKey());
            if (!(entity instanceof LivingEntity lord) || lord.isRemoved()) continue;
            float age = now - shown.since() + partial;
            float left = shown.until() - now - partial;
            glow = UniquenessLayer.pulse(age, e.getKey());
            double x = Mth.lerp(partial, lord.xo, lord.getX()), y = Mth.lerp(partial, lord.yo, lord.getY()), z = Mth.lerp(partial, lord.zo, lord.getZ());
            float yaw = Mth.rotLerp(partial, lord.yBodyRotO, lord.yBodyRot);
            if (shown.style() == LordVisuals.MANIFEST) {
                manifest(event, x, y, z, yaw, age, left);
                continue;
            }
            pose.pushPose();
            pose.translate(x - cam.x, y - cam.y, z - cam.z);
            pose.mulPose(Axis.YP.rotationDegrees(180f - yaw));                // model -Z is the Lord's front, +Z behind
            throne(pose, buffers, age);
            pose.popPose();
            drew = true;
        }
        if (drew) buffers.endBatch();
    }

    /** The Embodiment of the Sefirah Castle: its own Door of Light, at half its size, with its light before it. */
    private static void manifest(RenderLevelStageEvent event, double x, double y, double z, float yaw, float age, float left) {
        float k = Math.min(ease(Math.min(1f, age / 30f)), ease(Math.min(1f, left / 20f)));
        var f = CastleScenery.frame(event);
        double far = LordOfMysteriesSkill.DOOR_BEHIND, dx = x + Mth.sin(yaw * Mth.DEG_TO_RAD) * far, dz = z - Mth.cos(yaw * Mth.DEG_TO_RAD) * far;
        double foot = y + 3 * SIZE - 5 * (1 - k);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        GATE.draw(f, dx, foot, dz, (90 - yaw) * Mth.DEG_TO_RAD, SIZE, k, 10, true);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        CastleScenery.fogShader();
        RenderSystem.setShaderTexture(0, com.mcslop.tensuralotm.TensuraLotm.id("textures/misc/fog_puff.png"));
        var b = CastleScenery.begin();
        double fx = -Mth.sin(yaw * Mth.DEG_TO_RAD), fz = Mth.cos(yaw * Mth.DEG_TO_RAD);
        CastleScenery.sprite(b, f, dx + fx, foot + 5.5, dz + fz, 13 * k, 16 * k, 0, 0.62f, 0.74f, 1f, 0.3f * k);
        for (int i = 0; i < 40; i++) {                                         // what it draws in
            float life = Mth.frac(age * (0.012f + 0.014f * CastleScenery.hash(i, 71)) + CastleScenery.hash(i, 72)), off = (CastleScenery.hash(i, 73) * 2 - 1) * (1 - life) * 9, out = 16 * (1 - life);
            CastleScenery.sprite(b, f, dx + fx * out + fz * off, y + 0.4 + 5 * CastleScenery.hash(i, 74) * (0.4 + 0.6 * life), dz + fz * out - fx * off,
                    0.18f, 0.18f, 0, 0.8f, 0.88f, 1f, Mth.sin(life * Mth.PI) * k);
        }
        CastleScenery.end(b);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /** The Lord at the head of the table in the Sefirah Castle. */
    private static void throne(PoseStack pose, MultiBufferSource buffers, float age) {
        float k = ease(Math.min(1f, age / 30f));
        float size = 9f * k * (1f + 0.02f * Mth.sin(age * 0.06f));
        pose.pushPose();
        pose.translate(0, DOOR_HALF * size + 0.1f, 1.4f);
        door(pose, buffers, size);
        pose.popPose();
        for (int i = 0; i < 4; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(age * 0.9f + i * 90f));
            pose.translate(0, 2.2f + 0.4f * Mth.sin(age * 0.04f + i), 2.2f);
            pose.mulPose(Axis.YP.rotationDegrees(age * 2f + i * 50f));
            door(pose, buffers, 1.8f * k);
            pose.popPose();
        }
    }

    private static float glow = 1f;

    private static void door(PoseStack pose, MultiBufferSource buffers, float size) {
        if (size < 0.02f) return;
        pose.scale(size, -size, size);                                       // the bridge's models are Y-down
        UniquenessLayer.draw(pose, buffers, "lom_door", LightTexture.FULL_BRIGHT, glow);
    }

    private static float ease(float t) {
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    private LordManifestation() {}
}
