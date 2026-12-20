package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.UniquenessLooks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.Set;

/**
 * Draws a held Uniqueness on its holder, in the form the LOTM wiki gives it (models: blender/uniqueness_models.py):
 * the Fool's black coat, long cloak and gold-edged, yellow-lined hood and the Error's black gloves are worn; the Door's star-speckled cane is carried in the
 * right hand (at the hip while the hand holds something); the Darkness scythe and the Red Priest's banner are borne on the
 * back; the rest (Sun, Wheel of Fortune, Tyrant, Visionary, Abyss, Mother, Demoness, Justiciar) float over the
 * shoulder. Glowing parts (stars, the sun, lightning...) are drawn full-bright.
 * The Lord of Mysteries, who holds the Fool's, the Error's and the Door's together, wears all three: coat, gloves and cane,
 * with dark, glassy tentacles pouring out from under the cloak (after the official art of the Fool).
 * (The Door of Light within the coat of the Lord's mythical form: LordOfMysteriesForm.)
 */
public class UniquenessLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** Models exported with normally lit parts, and with glowing parts ("<name>_glow"). */
    static final Set<String> LIT = Set.of("abyss_void", "darkness_scythe", "demoness_statue", "door_cane", "door_cane_star", "error_left_arm",
            "error_right_arm", "fool_body", "fool_cloak", "fool_head", "fool_left_arm", "fool_left_leg", "fool_right_arm", "fool_right_leg",
            "justiciar_book", "mother_soil", "red_priest_banner", "tyrant_storm", "visionary_mind", "wheel_of_fortune_die");
    static final Set<String> GLOW = Set.of("abyss_void", "darkness_scythe", "demoness_statue", "door_cane", "door_cane_star", "justiciar_book",
            "sun", "tyrant_storm", "visionary_mind", "lom_door");
    private static final float PX = 1 / 16f;
    /** The one being drawn now is more than 40 blocks away. */
    private static boolean far;

    public UniquenessLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    private static final java.util.Map<String, ModelResourceLocation> PLACES = new java.util.HashMap<>(), GLOWS = new java.util.HashMap<>();

    private static ModelResourceLocation location(String file) {
        return PLACES.computeIfAbsent(file, f -> ModelResourceLocation.standalone(TensuraLotm.id("uniqueness/" + f)));
    }

    private static ModelResourceLocation glowing(String name) {
        return GLOWS.computeIfAbsent(name, n -> location(n + "_glow"));
    }

    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (String name : LIT) event.register(location(name));
        for (String name : GLOW) event.register(glowing(name));
    }

    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new UniquenessLayer(renderer));
        }
    }

    static void draw(PoseStack pose, MultiBufferSource buffers, String name, int light) {
        draw(pose, buffers, name, light, 1f);
    }

    /** The glow of the "_glow" parts is drawn at {@code glow} brightness (a slow pulse, for living light). */
    static void draw(PoseStack pose, MultiBufferSource buffers, String name, int light, float glow) {
        var consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        var models = Minecraft.getInstance().getModelManager();
        if (LIT.contains(name)) {
            BakedModel model = models.getModel(location(name));
            QuadMesh.of(model).draw(pose.last(), consumer, light, OverlayTexture.NO_OVERLAY);
        }
        if (GLOW.contains(name)) {
            BakedModel model = models.getModel(glowing(name));
            QuadMesh mesh = QuadMesh.of(model);
            mesh.draw(pose.last(), consumer, mesh.faces, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
    }

    private static void onPart(PoseStack pose, MultiBufferSource buffers, ModelPart part, String name, int light) {
        if (!part.visible) return;
        pose.pushPose();
        part.translateAndRotate(pose);
        draw(pose, buffers, name, light);
        pose.popPose();
    }

    /** The pulse of glowing parts: between 0.7 and 1, its own rhythm per {@code phase}. */
    static float pulse(float age, float phase) {
        return 0.85f + 0.15f * Mth.sin(age * 0.12f + phase);
    }

    private static void coat(PoseStack pose, MultiBufferSource buffers, PlayerModel<AbstractClientPlayer> m, AbstractClientPlayer player,
                             int light, float partialTick, float age) {
        onPart(pose, buffers, m.body, "fool_body", light);
        if (m.body.visible) {                                // the long cloak, swinging and rippling (UniquenessRigs)
            pose.pushPose();
            m.body.translateAndRotate(pose);
            if (!far && UniquenessRigs.available()) UniquenessRigs.cloak(pose, buffers, light, player, partialTick, age, m.rightLeg.xRot, m.leftLeg.xRot);
            else draw(pose, buffers, "fool_cloak", light);
            pose.popPose();
        }
        // the hood is drawn up over the head; a helmet takes its place
        if (player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) {
            onPart(pose, buffers, m.head, "fool_head", light);
        }
        onPart(pose, buffers, m.rightArm, "fool_right_arm", light);
        onPart(pose, buffers, m.leftArm, "fool_left_arm", light);
        onPart(pose, buffers, m.rightLeg, "fool_right_leg", light);
        onPart(pose, buffers, m.leftLeg, "fool_left_leg", light);
    }

    /** The black gloves, Worms of Time trailing from their fingertips (UniquenessRigs.threads). */
    private static void gloves(PoseStack pose, MultiBufferSource buffers, PlayerModel<AbstractClientPlayer> m, int light,
                               float age, float swing) {
        onPart(pose, buffers, m.rightArm, "error_right_arm", light);
        onPart(pose, buffers, m.leftArm, "error_left_arm", light);
        if (far) return;
        for (int side : new int[]{-1, 1}) {
            ModelPart arm = side < 0 ? m.rightArm : m.leftArm;
            if (!arm.visible) continue;
            pose.pushPose();
            arm.translateAndRotate(pose);
            UniquenessRigs.threads(pose, buffers, age, swing, side);
            pose.popPose();
        }
    }

    /** The cane's star crest, turning slowly in its silver ring, twinkling as it turns. Drawn in the cane's space. */
    static void caneStar(PoseStack pose, MultiBufferSource buffers, int light, float age, float phase) {
        pose.pushPose();
        pose.translate(0, -2.55f * PX, 0);                                     // the centre of the ring
        pose.mulPose(Axis.ZP.rotationDegrees(age * 1.6f + phase * 40f));
        pose.translate(0, 2.55f * PX, 0);
        draw(pose, buffers, "door_cane_star", light, pulse(age * 1.7f, phase));
        pose.popPose();
    }

    private static final net.minecraft.resources.ResourceLocation MARK = TensuraLotm.id("textures/entity/door_mark.png");

    /** The Door of Light, small and faint, on the forehead of whoever holds the castle firmly (link/DoorGifts). A helmet hides it. */
    private static void mark(PoseStack pose, MultiBufferSource buffers, ModelPart head, AbstractClientPlayer player, float age) {
        if (!head.visible || !player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) return;
        pose.pushPose();
        head.translateAndRotate(pose);
        var vc = buffers.getBuffer(RenderType.eyes(MARK));
        var last = pose.last();
        int light = (int) (255 * (0.80f + 0.20f * Mth.sin(age * 0.06f)));      // added to what is below, so brightness is strength
        float w = 1.5f * PX, top = -8.1f * PX, bottom = -4.5f * PX, z = -4.62f * PX;
        for (int i = 0; i < 4; i++) {
            float u = i == 0 || i == 3 ? 0 : 1, v = i < 2 ? 1 : 0;
            vc.addVertex(last, (u * 2 - 1) * w, v == 0 ? top : bottom, z).setColor(light, light, light, 255).setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(last, 0, 0, -1);
        }
        pose.popPose();
    }

    private static void cane(PoseStack pose, MultiBufferSource buffers, PlayerModel<AbstractClientPlayer> m, AbstractClientPlayer player,
                             int light, float age) {
        pose.pushPose();
        if (player.getMainHandItem().isEmpty()) {           // the cane in hand, its tip a little ahead
            m.rightArm.translateAndRotate(pose);
            pose.translate(-1 * PX, 10.0 * PX, -4.0 * PX);   // held before the fist, its silver crest showing
            pose.mulPose(Axis.XP.rotationDegrees(-12));
        } else {                                             // at the left hip
            m.body.translateAndRotate(pose);
            pose.translate(4.9 * PX, 8.5 * PX, -0.6 * PX);
            pose.mulPose(Axis.ZP.rotationDegrees(-16));
        }
        draw(pose, buffers, "door_cane", light, pulse(age, 0f));       // the specks down the shaft twinkle
        caneStar(pose, buffers, light, age, 0f);
        pose.popPose();
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
                       float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (player.isInvisible()) return;
        if (com.mcslop.tensuralotm.link.DoorGifts.CLIENT_MARKED.contains(player.getId())) mark(pose, buffers, getParentModel().head, player, ageInTicks);
        String pathway = UniquenessLooks.SHOWN.get(player.getId());
        if (pathway == null) return;
        // from afar nobody sees the cloak ripple or the threads sway: the still models will do
        far = player.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > 40 * 40;
        PlayerModel<AbstractClientPlayer> m = getParentModel();
        switch (pathway) {
            case "fool" -> coat(pose, buffers, m, player, light, partialTick, ageInTicks);
            case "error" -> gloves(pose, buffers, m, light, ageInTicks, limbSwingAmount);
            case "door" -> cane(pose, buffers, m, player, light, ageInTicks);
            case "lord_of_mysteries" -> {
                coat(pose, buffers, m, player, light, partialTick, ageInTicks);
                LordTentacles.draw(pose, buffers, m.body, m.rightArm, m.leftArm, player, light, partialTick, ageInTicks, far);
                gloves(pose, buffers, m, light, ageInTicks, limbSwingAmount);
                cane(pose, buffers, m, player, light, ageInTicks);
            }
            case "darkness" -> {
                pose.pushPose();
                m.body.translateAndRotate(pose);
                pose.translate(0, 7 * PX, 4.8 * PX);
                pose.mulPose(Axis.ZP.rotationDegrees(35 + Mth.sin(limbSwing * 0.6662f) * 4f * limbSwingAmount));
                pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(ageInTicks * 0.05f) * 1.5f));
                draw(pose, buffers, "darkness_scythe", light, pulse(ageInTicks, 1f));
                pose.popPose();
            }
            case "red_priest" -> {
                pose.pushPose();
                m.body.translateAndRotate(pose);
                pose.translate(0, -3 * PX, 4.9 * PX);
                float sway = (float) Math.sin(ageInTicks * 0.05f) * 1.5f + limbSwingAmount * 4f;
                pose.mulPose(Axis.XP.rotationDegrees(sway));
                draw(pose, buffers, "red_priest_banner", light);
                pose.popPose();
            }
            default -> {
                String model = switch (pathway) {
                    case "sun" -> "sun";
                    case "wheel_of_fortune" -> "wheel_of_fortune_die";
                    case "tyrant" -> "tyrant_storm";
                    case "visionary" -> "visionary_mind";
                    case "abyss" -> "abyss_void";
                    case "mother" -> "mother_soil";
                    case "demoness" -> "demoness_statue";
                    case "justiciar" -> "justiciar_book";
                    default -> null;
                };
                if (model == null) return;
                pose.pushPose();
                m.body.translateAndRotate(pose);
                float bob = (float) Math.sin(ageInTicks * 0.08f) * 0.8f;
                float orbit = ageInTicks * 0.02f;                     // drifting around the shoulder
                pose.translate((-9 + Mth.sin(orbit) * 1.2f) * PX, (-7 + bob) * PX, (3 + Mth.cos(orbit) * 1.2f) * PX);
                pose.mulPose(Axis.YP.rotationDegrees(ageInTicks * (pathway.equals("wheel_of_fortune") ? 3f : 1.5f)));
                if (pathway.equals("wheel_of_fortune")) pose.mulPose(Axis.XP.rotationDegrees(ageInTicks * 2.2f));
                pose.scale(0.7f, 0.7f, 0.7f);
                draw(pose, buffers, model, light, pulse(ageInTicks, 2f));
                pose.popPose();
            }
        }
    }
}
