package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.CastleFogSync;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.joml.Quaternionf;

/**
 * The gray fog of the Sefirah Castle (wiki: Tarot Club). Above the gray fog, every guest at the long bronze table is
 * shrouded in it: the others see only a blurred, fog-wrapped shape, never a face or a name, and the master at the head
 * of the table is hidden deepest of all, a figure in thick fog. The master alone looks through it: to the master the
 * guests' fog is a thin veil. Name tags are hidden in the castle (identities stay secret), except to the master.
 * Drawn as soft camera-facing puffs that drift around each player, so it also covers mythical forms.
 */
public final class CastleFog {
    private static final ResourceLocation PUFF = TensuraLotm.id("textures/misc/fog_puff.png");

    private enum Density {
        /** The master looking at a guest. */
        VEIL(9, 0.28f, 0.62f, 0.70f),
        /** A guest looking at themself (third person). */
        OWN(14, 0.55f, 0.72f, 0.80f),
        /** A guest looking at another guest: shape only. */
        THICK(40, 0.92f, 0.78f, 1.15f),
        /** Anyone but the master looking at the master: deepest, darkest fog. */
        MASTER(44, 0.95f, 0.55f, 1.25f),
        /** The master is the Lord of Mysteries: a gray swirl, through which the tentacles and the Door of Light show. */
        LORD(16, 0.45f, 0.66f, 1.10f);

        final int puffs;
        final float alpha, shade, size;

        Density(int puffs, float alpha, float shade, float size) {
            this.puffs = puffs;
            this.alpha = alpha;
            this.shade = shade;
            this.size = size;
        }
    }

    private static boolean inCastle() {
        var level = Minecraft.getInstance().level;
        return level != null && level.dimension() == CastleFogSync.CASTLE;
    }

    /** Players, and the members of the Tarot Club. */
    private static boolean atTable(net.minecraft.world.entity.Entity e) {
        return e instanceof Player || e instanceof com.mcslop.tensuralotm.club.MemberEntity;
    }

    private static Density density(LivingEntity entity) {
        Minecraft mc = Minecraft.getInstance();
        boolean viewerIsMaster = CastleFogSync.clientViewerIsOwner;
        boolean isMaster = entity.getId() == CastleFogSync.clientOwner;
        boolean isSelf = mc.player != null && entity.getId() == mc.player.getId();
        if (isMaster && !viewerIsMaster && com.mcslop.tensuralotm.link.LordVisuals.CLIENT.containsKey(entity.getId())) return Density.LORD;
        if (isMaster) return viewerIsMaster ? null : Density.MASTER;   // the master sees their own form clearly
        if (viewerIsMaster) return Density.VEIL;
        return isSelf ? Density.OWN : Density.THICK;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onRender(RenderLivingEvent.Pre<?, ?> event) {
        if (event.isCanceled()) shroud(event);           // drawn as something else (a mythical form), and that is done by now
    }

    /** After the body, or the puffs would stand in front of it and cut holes into it. */
    @SubscribeEvent
    public static void onRendered(RenderLivingEvent.Post<?, ?> event) {
        shroud(event);
    }

    private static void shroud(RenderLivingEvent<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (!atTable(entity) || !inCastle()) return;
        Density d = density(entity);
        if (d == null) return;
        Minecraft mc = Minecraft.getInstance();
        PoseStack pose = event.getPoseStack();
        VertexConsumer vc = event.getMultiBufferSource().getBuffer(RenderType.entityTranslucentEmissive(PUFF));
        Quaternionf camera = mc.getEntityRenderDispatcher().cameraOrientation();
        float time = (entity.tickCount + event.getPartialTick()) / 20f;
        float height = Math.max(entity.getBbHeight(), 1.8f);
        float width = Math.max(entity.getBbWidth(), 0.6f);
        int light = Math.max(event.getPackedLight(), LightTexture.pack(10, 10));
        long seed = entity.getUUID().getLeastSignificantBits();
        int c = (int) (255 * d.shade);
        // towards the viewer: fog inside the body hides nothing
        var near = mc.gameRenderer.getMainCamera().getPosition().subtract(entity.getPosition(event.getPartialTick()).add(0, height * 0.6, 0)).normalize().scale(width * 1.1);

        for (int i = 0; i < d.puffs; i++) {
            float r1 = hash(seed, i, 1), r2 = hash(seed, i, 2), r3 = hash(seed, i, 3), r4 = hash(seed, i, 4);
            // spread over the whole body, weighted towards the head and chest so a face is never seen
            float y = height * Mth.clamp(0.08f + 0.97f * (float) Math.sqrt(r1), 0f, 1.05f);
            float angle = r2 * Mth.TWO_PI + time * (0.15f + 0.25f * r3) * (i % 2 == 0 ? 1 : -1);
            float radius = width * (0.15f + 0.55f * r3);
            float x = Mth.cos(angle) * radius, z = Mth.sin(angle) * radius;
            y += Mth.sin(time * (0.6f + r4) + i) * 0.06f;
            float size = d.size * (0.55f + 0.6f * r4) * Math.max(1f, height / 1.8f) * 0.75f;
            float breathe = 0.85f + 0.15f * Mth.sin(time * 0.8f + i * 1.7f);
            int a = (int) (255 * d.alpha * breathe);

            pose.pushPose();
            pose.translate(x + near.x, y + near.y, z + near.z);
            pose.mulPose(camera);
            pose.mulPose(com.mojang.math.Axis.ZP.rotation(r1 * Mth.TWO_PI + time * 0.1f));
            pose.scale(size, size, size);
            PoseStack.Pose p = pose.last();
            vertex(vc, p, -0.5f, -0.5f, 0f, 1f, c, a, light);
            vertex(vc, p, 0.5f, -0.5f, 1f, 1f, c, a, light);
            vertex(vc, p, 0.5f, 0.5f, 1f, 0f, c, a, light);
            vertex(vc, p, -0.5f, 0.5f, 0f, 0f, c, a, light);
            pose.popPose();
        }
    }

    /** No names above the gray fog: the guests do not know one another. The master knows them all. */
    @SubscribeEvent
    public static void onNameTag(RenderNameTagEvent event) {
        if (atTable(event.getEntity()) && inCastle() && !CastleFogSync.clientViewerIsOwner) {
            event.setCanRender(TriState.FALSE);
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float u, float v, int c, int a, int light) {
        vc.addVertex(p, x, y, 0f).setColor(c, c, Math.min(255, c + 8), a).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0f, 0f, 1f);
    }

    private static float hash(long seed, int i, int salt) {
        long h = seed * 0x9E3779B97F4A7C15L + i * 0xBF58476D1CE4E5B9L + salt * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        h *= 0x7FB5D329728EA185L;
        h ^= h >>> 27;
        return (h >>> 40) / (float) (1L << 24);
    }

    private CastleFog() {}
}
