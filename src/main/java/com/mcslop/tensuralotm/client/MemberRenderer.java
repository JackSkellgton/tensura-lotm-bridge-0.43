package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.club.MemberEntity;
import com.mcslop.tensuralotm.club.TarotClub;
import com.mojang.blaze3d.vertex.PoseStack;
import de.jakob.lotm.rewards.ContestRewards;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.jetbrains.annotations.NotNull;

/** A Tarot Club member: one of LOTMCraft's NPC skins, sitting at the table or on the ground when told to stay. */
public final class MemberRenderer extends MobRenderer<MemberEntity, MemberRenderer.Body> {
    private final Body wide, slim;

    public MemberRenderer(EntityRendererProvider.Context context) {
        super(context, new Body(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        wide = model;
        slim = new Body(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(TarotClub.MEMBER.get(), MemberRenderer::new);
    }

    @Override
    public void render(@NotNull MemberEntity e, float yaw, float partialTick, @NotNull PoseStack pose, @NotNull MultiBufferSource buffers, int light) {
        model = ContestRewards.isSlimSkin(e.getSkinName()) ? slim : wide;
        pose.pushPose();
        if (!e.seated() && e.isOrderedToSit() && e.walkAnimation.speed() < 0.1f) pose.translate(0, -0.6f, 0);
        super.render(e, yaw, partialTick, pose, buffers, light);
        pose.popPose();
    }

    @Override
    public @NotNull ResourceLocation getTextureLocation(@NotNull MemberEntity e) {
        return e.getSkinTexture();
    }

    static final class Body extends PlayerModel<MemberEntity> {
        Body(ModelPart root, boolean slim) {
            super(root, slim);
        }

        @Override
        public void setupAnim(@NotNull MemberEntity e, float walk, float walkAmount, float age, float headYaw, float headPitch) {
            boolean stays = !e.seated() && e.isOrderedToSit() && walkAmount < 0.1f;
            riding = e.seated() || stays;
            super.setupAnim(e, walk, walkAmount, age, headYaw, headPitch);
            if (!e.seated()) return;
            // hands folded on the table, each a little different, and never quite still
            float own = (e.getUUID().getLeastSignificantBits() & 255) / 255f;
            float breath = Mth.sin(age * 0.05f + own * 6f);
            rightArm.xRot = -0.95f + breath * 0.02f;
            leftArm.xRot = -0.95f - breath * 0.02f;
            rightArm.yRot = -0.35f - own * 0.2f;
            leftArm.yRot = 0.35f + (1 - own) * 0.2f;
            rightArm.zRot = leftArm.zRot = 0;
            head.xRot += 0.06f + breath * 0.03f;
            hat.copyFrom(head);
            rightSleeve.copyFrom(rightArm);
            leftSleeve.copyFrom(leftArm);
        }
    }
}
