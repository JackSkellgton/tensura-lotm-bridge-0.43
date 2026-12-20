package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.artifact.ArtifactFx;
import com.mcslop.tensuralotm.artifact.ArtifactItems;
import com.mcslop.tensuralotm.artifact.BloodVesselItem;
import com.mcslop.tensuralotm.compat.CuriosLink;
import com.mcslop.tensuralotm.mixin.client.ItemInHandRendererAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;

/**
 * Artifacts on the body of whoever wears them. The Blood Vessel Thief grows onto the arm that used it: it lies along the outside of it and sends
 * tendrils round it and into the skin, and lets go the same way (model: blood_vessel_worn). The Sun Brooch and the Sun Emblem are pinned to the chest when
 * they are worn in their Curios slot.
 */
public final class WornArtifacts extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ModelResourceLocation VESSEL = ModelResourceLocation.standalone(TensuraLotm.id("item/blood_vessel_worn")),
            VESSEL_FAR = ModelResourceLocation.standalone(TensuraLotm.id("item/far/blood_vessel_worn"));     // lighter, for all but one's own eyes
    private static final boolean CURIOS = ModList.get().isLoaded("curios");
    private static final float PX = 1 / 16f, GROWING = 22, LETTING_GO = 10;

    private WornArtifacts(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(VESSEL);
        event.register(VESSEL_FAR);
    }

    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new WornArtifacts(renderer));
        }
    }

    // ---- the Blood Vessel Thief --------------------------------------------------------------------------------------------------
    /** The vessel on this one's arm, or null. */
    private static ArtifactFx.Shown worn(LivingEntity e) {
        return ArtifactFx.CLIENT.get(ArtifactFx.Kind.WORN + ":" + e.getId());
    }

    private static HumanoidArm arm(ArtifactFx.Shown worn) {
        return worn.size() > 0.5f ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
    }

    /** The model's faces, in the order in which it grows: the vessel, then its tendrils round the arm. Made anew when the models are. */
    private record Grown(BakedModel model, QuadMesh mesh, float[] comesAt) {}

    private static Grown near, far;

    private static Grown sort(BakedModel model) {
        record Face(BakedQuad quad, float at) {}
        List<Face> all = new ArrayList<>();
        for (BakedQuad quad : model.getQuads(null, null, RandomSource.create(0), ModelData.EMPTY, null)) {
            int[] v = quad.getVertices();
            int stride = v.length / 4;
            float x = 0, y = 0, z = 0;
            for (int i = 0; i < 4; i++) {
                x += Float.intBitsToFloat(v[i * stride]) / 4;
                y += Float.intBitsToFloat(v[i * stride + 1]) / 4;
                z += Float.intBitsToFloat(v[i * stride + 2]) / 4;
            }
            float round = (float) (Math.abs(Mth.atan2(z - 0.5f, 0.5f - x)) / Math.PI);          // 0 at the vessel, 1 on the other side of the arm
            all.add(new Face(quad, Mth.clamp(0.85f * round + 0.15f * Math.abs(y - 0.5f) / 0.4f, 0, 1)));
        }
        all.sort((a, b) -> Float.compare(a.at(), b.at()));
        float[] comesAt = new float[all.size()];
        for (int i = 0; i < comesAt.length; i++) comesAt[i] = all.get(i).at();
        return new Grown(model, new QuadMesh(all.stream().map(Face::quad).toList()), comesAt);
    }

    /** Draws it on an arm whose own pose is already set. */
    private static void vessel(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity e, ArtifactFx.Shown worn, boolean slim, boolean sleeve, boolean own, float partial) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(own ? VESSEL : VESSEL_FAR);
        Grown grows = own ? near : far;
        if (grows == null || model != grows.model) {
            grows = sort(model);
            if (own) near = grows;
            else far = grows;
        }
        float[] comesAt = grows.comesAt;
        float now = e.level().getGameTime() + partial, grown = Math.min((now - worn.since()) / GROWING, (worn.until() - now) / LETTING_GO);
        if (grown <= 0) return;
        boolean left = arm(worn) == HumanoidArm.LEFT;
        float beat = Mth.frac(now / 24f), swell = 1 + 0.035f * (float) (Math.exp(-Math.pow((beat - 0.15) * 14, 2)) + 0.6 * Math.exp(-Math.pow((beat - 0.36) * 14, 2)));
        pose.pushPose();
        pose.translate((left ? 1 : -1) * (slim ? 0.5f : 1f) * PX, 4 * PX, 0);
        pose.mulPose(Axis.XP.rotationDegrees(180));
        if (left) pose.mulPose(Axis.YP.rotationDegrees(180));
        float wide = sleeve ? 1.28f : 1;                                                  // over armour
        pose.scale(wide * swell * (slim ? 0.80f : 1), 1, wide * swell);
        pose.translate(-0.5f, -0.5f, -0.5f);
        VertexConsumer to = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        float until = grown >= 1 ? 2 : grown;
        int out = 0;
        while (out < comesAt.length && comesAt[out] <= until) out++;
        grows.mesh.draw(pose.last(), to, out, 1, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private static boolean slim(AbstractClientPlayer p) {
        return p.getSkin().model() == PlayerSkin.Model.SLIM;
    }

    private static boolean armoured(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ArmorItem;
    }

    /** In first person, wherever the game draws the bare arm. */
    @SubscribeEvent
    public static void onArm(RenderArmEvent event) {
        AbstractClientPlayer p = event.getPlayer();
        ArtifactFx.Shown worn = worn(p);
        if (worn == null || arm(worn) != event.getArm()) return;
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer renderer)) return;
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        model.attackTime = 0;
        model.crouching = false;
        model.swimAmount = 0;
        model.setupAnim(p, 0, 0, 0, 0, 0);
        ModelPart arm = event.getArm() == HumanoidArm.LEFT ? model.leftArm : model.rightArm;
        arm.xRot = 0;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        arm.translateAndRotate(pose);
        vessel(pose, event.getMultiBufferSource(), event.getPackedLight(), p, worn, slim(p), false, true, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
        pose.popPose();
    }

    /** A hand whose vessel has gone into its arm is empty: the arm is drawn, not the item. */
    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !(event.getItemStack().getItem() instanceof BloodVesselItem) || !BloodVesselItem.joined(event.getItemStack(), mc.player.level().getGameTime())) return;
        event.setCanceled(true);
        if (mc.player.isInvisible()) return;
        HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? mc.player.getMainArm() : mc.player.getMainArm().getOpposite();
        event.getPoseStack().pushPose();
        ((ItemInHandRendererAccess) mc.gameRenderer.itemInHandRenderer).tensuralotm$renderPlayerArm(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(),
                event.getEquipProgress(), event.getSwingProgress(), arm);
        event.getPoseStack().popPose();
    }

    // ---- on the body -------------------------------------------------------------------------------------------------------------
    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float limbSwing, float limbSwingAmount, float partial, float age, float yaw, float pitch) {
        if (p.isInvisible() || p.isSpectator()) return;
        ArtifactFx.Shown worn = worn(p);
        if (worn != null) {
            ModelPart arm = arm(worn) == HumanoidArm.LEFT ? getParentModel().leftArm : getParentModel().rightArm;
            if (arm.visible) {
                pose.pushPose();
                arm.translateAndRotate(pose);
                vessel(pose, buffers, light, p, worn, slim(p), armoured(p), false, partial);
                pose.popPose();
            }
        }
        if (CURIOS && getParentModel().body.visible && p.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < 48 * 48) {
            pinned(pose, buffers, light, p, ArtifactItems.SUN_BROOCH.get(), 0.24f);
            pinned(pose, buffers, light, p, ArtifactItems.SUN_EMBLEM.get(), 0.26f);
        }
    }

    /** On the left side of the chest, over the heart. */
    private void pinned(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, Item item, float size) {
        ItemStack stack = CuriosLink.find(p, item);
        if (stack.isEmpty()) return;
        BakedModel model = Minecraft.getInstance().getItemRenderer().getModel(stack, p.level(), p, 0).applyTransform(ItemDisplayContext.FIXED, new PoseStack(), false);   // the lighter one
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        pose.translate(2.05f * PX, 3.2f * PX, (armoured(p) ? -3.25f : -2.45f) * PX);
        pose.mulPose(Axis.XP.rotationDegrees(180));
        pose.scale(size, size, size);
        pose.translate(-0.5f, -0.5f, -0.5f);
        VertexConsumer to = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        QuadMesh.of(model).draw(pose.last(), to, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
