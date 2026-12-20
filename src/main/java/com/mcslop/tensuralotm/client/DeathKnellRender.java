package com.mcslop.tensuralotm.client;

import com.google.common.base.Suppliers;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.artifact.ArtifactItems;
import com.mcslop.tensuralotm.artifact.DeathKnellItem;
import com.mcslop.tensuralotm.artifact.KnellMode;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.redspace.irons_artifice.client.gun.GunGeoModel;
import io.redspace.irons_artifice.client.gun.GunInHandRenderer;
import io.redspace.irons_artifice.item.GunItem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

import java.util.function.Supplier;

/**
 * How Death Knell looks when it is one of Iron's Arms 'n Artifice's guns: our model and texture on that mod's bones, moved
 * by that mod's own blackpowder revolver animations (named here, loaded from that mod at run time). On top of them:
 *  - the hammer rests down and only snaps when the gun fires; in the lethal modes it stands cocked, as in the novel;
 *  - changing the mode tips the gun for a moment as the thumb works the hammer;
 *  - while a mode draws on spirituality, the silver engraving glows crimson and beats like a slow bell.
 */
public final class DeathKnellRender {
    private DeathKnellRender() {}

    private static final ResourceLocation ANIMATIONS =
            ResourceLocation.fromNamespaceAndPath("irons_artifice", "animations/item/blackpowder_revolver.animation.json");
    private static final ResourceLocation GLOW = TensuraLotm.id("textures/item/death_knell_glow.png");

    // The gun in the local player's own hand: where its hammer and glow are between two modes
    private static KnellMode shown = KnellMode.NORMAL;
    private static long changedAt, lastFrame;
    private static float cocked, heat;

    static int rounds(ItemStack gun) {
        return GunItem.getMagazine(gun).count();
    }

    /** Iron's own screen for the modifiers of the gun in hand. */
    static void openModifiers() {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                io.redspace.irons_artifice.network.packets.ServerboundOpenModifierMenuPacket.INSTANCE);
    }

    /** After Iron's has given every gun its renderer (this mod loads after it). */
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (!(ArtifactItems.DEATH_KNELL.get() instanceof GunItem gun)) return;
        gun.geoRenderProvider.setValue(new GeoRenderProvider() {
            private final Supplier<Renderer> renderer = Suppliers.memoize(Renderer::new);

            @Override
            public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                return renderer.get();
            }
        });
    }

    private static boolean firstPerson(ItemDisplayContext c) {
        return c == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || c == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
    }

    private static float strength(KnellMode mode) {
        return switch (mode) {
            case NORMAL -> 0f;
            case WEAKNESS -> 0.55f;
            case LETHAL, SLAUGHTER -> 0.8f;
            case LETHAL_SLAUGHTER -> 1f;
        };
    }

    private static void follow(KnellMode mode) {
        long now = Util.getMillis();
        if (mode != shown) {
            shown = mode;
            changedAt = now;
        }
        float dt = Mth.clamp((now - lastFrame) / 1000f, 0f, 0.1f);
        lastFrame = now;
        cocked = Mth.approach(cocked, mode.lethal ? 1f : 0f, dt * 7f);
        heat = Mth.approach(heat, strength(mode), dt * 2.5f);
    }

    private static final class Model extends GunGeoModel {
        Model() {
            super(TensuraLotm.id("death_knell"));
        }

        @Override
        public ResourceLocation getAnimationResource(GunItem animatable) {
            return ANIMATIONS;
        }

        @Override
        protected void handleGunAdjustments(GunItem gun, AnimationState<GunItem> state) {
            super.handleGunAdjustments(gun, state);
            ItemStack stack = state.getData(DataTickets.ITEMSTACK);
            if (stack == null) return;
            KnellMode mode = DeathKnellItem.mode(stack);
            boolean own = firstPerson(state.getData(DataTickets.ITEM_RENDER_PERSPECTIVE));
            float raised = own ? cocked : mode.lethal ? 1f : 0f;
            Object controller = gun.getAnimatableInstanceCache().getManagerForId(instance(stack)).getAnimationControllers().get("Actions");
            if (controller instanceof GunItem.OffsetableAnimationController<?> action && action.isTriggeredAnimation("fire")
                    && action.getCurrentAnimationTime() < 0.3) {
                raised = 1f;                                  // the trigger throws the hammer, then lets it lie
            }
            float lift = raised;
            getBone("hammer").ifPresent(b -> b.setRotX(Mth.lerp(lift, b.getInitialSnapshot().getRotX(), b.getRotX())));
        }

        private static long instance(ItemStack stack) {
            return software.bernie.geckolib.animatable.GeoItem.getId(stack);
        }
    }

    private static final class Renderer extends GunInHandRenderer {
        Renderer() {
            super(new Model());
            addRenderLayer(new Glow(this));
        }

        ItemDisplayContext perspective() {
            return renderPerspective;
        }

        @Override
        public void preRender(PoseStack pose, GunItem gun, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer,
                              boolean isReRender, float partialTick, int light, int overlay, int colour) {
            super.preRender(pose, gun, model, buffers, buffer, isReRender, partialTick, light, overlay, colour);
            if (isReRender || !firstPerson(renderPerspective) || getCurrentItemStack() == null) return;
            follow(DeathKnellItem.mode(getCurrentItemStack()));
            float t = (Util.getMillis() - changedAt) / 380f;
            if (changedAt == 0 || t >= 1f) return;
            float swing = Mth.sin(t * Mth.PI) * (1f - 0.35f * t);
            pose.translate(0, 0.25f, 0.1f);
            pose.mulPose(Axis.ZP.rotationDegrees(swing * 13f));
            pose.mulPose(Axis.XP.rotationDegrees(swing * 8f));
            pose.translate(0, -0.25f, -0.1f);
        }
    }

    /** The engraving, lit. */
    private static final class Glow extends GeoRenderLayer<GunItem> {
        private final Renderer gunRenderer;

        Glow(Renderer renderer) {
            super(renderer);
            this.gunRenderer = renderer;
        }

        @Override
        public void render(PoseStack pose, GunItem gun, BakedGeoModel model, RenderType type, MultiBufferSource buffers,
                           VertexConsumer buffer, float partialTick, int light, int overlay) {
            ItemStack stack = gunRenderer.getCurrentItemStack();
            if (stack == null || Minecraft.getInstance().level == null) return;
            float glow = firstPerson(gunRenderer.perspective()) ? heat : strength(DeathKnellItem.mode(stack));
            if (glow <= 0.01f) return;
            float beat = (Util.getMillis() % 1600L) / 1600f;
            glow *= 0.78f + 0.22f * (float) Math.exp(-3.2 * beat);              // struck, then fading, like a bell
            int c = Mth.clamp((int) (glow * 255), 0, 255);
            RenderType eyes = RenderType.entityTranslucentEmissive(GLOW);              // crimson over the silver, not added to it
            getRenderer().reRender(model, pose, buffers, gun, eyes, buffers.getBuffer(eyes), partialTick, LightTexture.FULL_BRIGHT, overlay,
                    c << 24 | 0xFFFFFF);
        }
    }
}
