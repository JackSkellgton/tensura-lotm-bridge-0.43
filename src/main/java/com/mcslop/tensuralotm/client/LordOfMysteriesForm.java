package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.link.UniquenessLooks;
import com.mcslop.tensuralotm.mixin.client.BBModelAccessor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import de.jakob.lotm.attachments.ModAttachments;
import de.jakob.lotm.attachments.TransformationComponent;
import de.jakob.lotm.rendering.TransformationRenderer;
import de.jakob.lotm.rendering.bbmodel.BBFormRenderer;
import de.jakob.lotm.rendering.bbmodel.BBModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The Lord of Mysteries in mythical-creature form. LOTMCraft already draws the Fool's form the way the wiki tells
 * Klein's: an empty black coat and deep hood, fog where a face should be, and smooth tentacles below. For the Lord the
 * bridge adds the two things the wiki gives the Lord of Mysteries: the bluish-black Door of Light deep within the shadows
 * of the coat (the Sefirah Castle, whose embodiment the Lord is), and the star-studded cane held by a tentacle.
 * The pieces follow the form's own animated bones (torso and right forearm).
 */
public final class LordOfMysteriesForm {
    private static final float PX = 1 / 16f;
    /** Where the pieces sit, in the form model's pixels relative to the bone they follow (see blender/lotm_form_preview.py). */
    private static final float[] DOOR_AT = {0f, -2.4f, -2.15f};
    private static final float TENTACLES = 1.45f;
    private static final float[] CANE_AT = {-0.6f, -4.8f, -0.8f};

    /** The form being drawn is the Lord's: its own short tentacles stay hidden (mixin/client/LordFormMixin), ours take their place. */
    public static boolean drawing;

    private static boolean lordForm(LivingEntity entity) {
        if (!(entity instanceof Player) || !"lord_of_mysteries".equals(UniquenessLooks.SHOWN.get(entity.getId()))) return false;
        TransformationComponent t = entity.getData(ModAttachments.TRANSFORMATION_COMPONENT);
        return t.isTransformed() && t.getTransformationIndex() == TransformationComponent.TransformationType.MYTHICAL_CREATURE.getIndex()
                && "fool".equals(t.getAdditionalData()) && BBFormRenderer.has("fool");
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void beforeRender(RenderLivingEvent.Pre<?, ?> event) {
        drawing = lordForm(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.LOW, receiveCanceled = true)
    public static void onRender(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        drawing = false;
        if (!lordForm(entity)) return;
        BBModel model = BBModel.get("fool");
        if (!(model instanceof BBModelAccessor bones)) return;
        int torso = model.boneIndex("torso_shell");
        int forearm = model.boneIndex("right_forearm");
        if (torso < 0 || forearm < 0) return;

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        float partialTick = event.getPartialTick();
        pose.pushPose();
        float s = TransformationRenderer.mythicalFormScale(entity);
        pose.scale(s, s, s);
        float form = BBFormRenderer.relativeScale("fool") * 2f;            // the form's own scale (BBFormRenderer)
        pose.scale(form, form, form);
        float yaw = Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
        pose.mulPose(Axis.YP.rotationDegrees(180f - yaw));

        int root = model.boneIndex("tentacles");
        if (root > 0 && entity instanceof net.minecraft.client.player.AbstractClientPlayer player) {
            int parent = bones.tensuralotm$parents()[root];
            float[] origins = bones.tensuralotm$origins();
            pose.pushPose();
            toBone(bones, parent, pose);
            pose.translate((origins[root * 3] - origins[parent * 3]) * PX, (origins[root * 3 + 1] - origins[parent * 3 + 1]) * PX, (origins[root * 3 + 2] - origins[parent * 3 + 2]) * PX);
            pose.scale(-TENTACLES, -TENTACLES, TENTACLES);
            pose.translate(0, -0.60f, 0);                                     // their roots are at the hem of the coat
            boolean far = player.distanceToSqr(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > 80 * 80;
            LordTentacles.drawForm(pose, buffers, player, light, partialTick, entity.tickCount + partialTick, far);
            pose.popPose();
        }

        pose.pushPose();
        toBone(bones, torso, pose);
        pose.translate(DOOR_AT[0] * PX, DOOR_AT[1] * PX, DOOR_AT[2] * PX);
        pose.scale(1, -1, 1);                                               // the bridge's models are Y-down
        UniquenessLayer.draw(pose, buffers, "lom_door", light, UniquenessLayer.pulse(entity.tickCount + partialTick, 0f));
        pose.popPose();

        pose.pushPose();
        toBone(bones, forearm, pose);
        pose.translate(CANE_AT[0] * PX, CANE_AT[1] * PX, CANE_AT[2] * PX);
        pose.mulPose(Axis.XP.rotationDegrees(-10));
        pose.scale(1, -1, 1);
        UniquenessLayer.draw(pose, buffers, "door_cane", light, UniquenessLayer.pulse(entity.tickCount + partialTick, 1.5f));
        UniquenessLayer.caneStar(pose, buffers, light, entity.tickCount + partialTick, 1.5f);
        pose.popPose();

        pose.popPose();
    }

    /** Applies the bone chain root..bone exactly as LOTMCraft's BBModel does when it renders (current animated pose). */
    private static void toBone(BBModelAccessor m, int bone, PoseStack pose) {
        int[] parents = m.tensuralotm$parents();
        float[] origins = m.tensuralotm$origins(), rest = m.tensuralotm$restRotations();
        float[] rotation = m.tensuralotm$rotation(), position = m.tensuralotm$position(), scale = m.tensuralotm$scale();
        Deque<Integer> chain = new ArrayDeque<>();
        for (int b = bone; b >= 0; b = parents[b]) chain.push(b);
        for (int b : chain) {
            int p = parents[b], i = b * 3;
            float px = p >= 0 ? origins[p * 3] : 0f, py = p >= 0 ? origins[p * 3 + 1] : 0f, pz = p >= 0 ? origins[p * 3 + 2] : 0f;
            pose.translate((origins[i] - px + position[i]) * PX, (origins[i + 1] - py + position[i + 1]) * PX,
                    (origins[i + 2] - pz + position[i + 2]) * PX);
            float rz = rest[i + 2] + rotation[i + 2], ry = rest[i + 1] + rotation[i + 1], rx = rest[i] + rotation[i];
            if (rz != 0f) pose.mulPose(Axis.ZP.rotation(rz));
            if (ry != 0f) pose.mulPose(Axis.YP.rotation(ry));
            if (rx != 0f) pose.mulPose(Axis.XP.rotation(rx));
            if (scale[i] != 1f || scale[i + 1] != 1f || scale[i + 2] != 1f) {
                pose.scale(Math.max(1.0E-4f, scale[i]), Math.max(1.0E-4f, scale[i + 1]), Math.max(1.0E-4f, scale[i + 2]));
            }
        }
    }

    private LordOfMysteriesForm() {}
}
