package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.FoolFates;
import com.mcslop.tensuralotm.link.PowerLooks;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.util.TriState;

import java.util.HashMap;
import java.util.Map;

/**
 * What somebody sees who walks the Fool's endless path (link/FoolFates moves them). Nothing says that a power is at work. It looks like a bad
 * connection: what is further off than a few steps is not there yet, and the others stand still and then are somewhere else. Only who looks
 * closely sees a figure far ahead that walks as they walk, and it is their own back.
 */
@EventBusSubscriber(modid = TensuraLotm.MODID, value = Dist.CLIENT)
public final class EndlessPathView {
    private EndlessPathView() {}

    private static final float NEAR = 5, FAR = 14.5f;
    /** From this many rounds on, the figure ahead sometimes looks back. */
    private static final int LOOKS_BACK = 6;

    /** Where somebody seems to stand, and until when. */
    private record Stuck(Vec3 at, long until) {}

    private static final Map<Integer, Stuck> STUCK = new HashMap<>();
    /** 0 to 1: how much of the world has gone. */
    private static float gone, before;
    private static int rounds;
    private static boolean drawing;

    private static PowerLooks.Shown road() {
        LocalPlayer me = Minecraft.getInstance().player;
        if (PowerLooks.CLIENT.isEmpty() || me == null) return null;
        PowerLooks.Shown s = PowerLooks.CLIENT.get(PowerLooks.Kind.LOOPED + ":" + me.getId());
        return s != null && s.until() >= me.level().getGameTime() ? s : null;
    }

    private static float gone(double partial) {
        float t = (float) Mth.lerp(partial, before, gone);
        return t * t * (3 - 2 * t);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        PowerLooks.Shown s = road();
        before = gone;
        gone = Mth.clamp(gone + (s == null ? -0.05f : 0.025f), 0, 1);
        if (s != null) rounds = (int) s.size();
        else if (!STUCK.isEmpty()) STUCK.clear();
    }

    /** The world beyond a few steps has not loaded. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onFog(ViewportEvent.RenderFog event) {
        float k = gone(event.getPartialTick());
        if (k <= 0 || event.getType() != FogType.NONE) return;
        float far = event.getFarPlaneDistance(), near = event.getNearPlaneDistance();
        event.setFarPlaneDistance(Math.min(far, Mth.lerp(k, Math.min(far, 96), FAR)));
        event.setNearPlaneDistance(Math.min(near, Mth.lerp(k, Math.min(near, 60), NEAR)));
        event.setFogShape(FogShape.CYLINDER);
        event.setCanceled(true);                                              // NeoForge: only then are the distances used
    }

    /** The others stand still for a moment and then are somewhere else. Only the picture does: what is struck is where they are. */
    @SubscribeEvent
    public static void onEntity(RenderLivingEvent.Pre<?, ?> event) {
        Entity e = event.getEntity();
        Minecraft mc = Minecraft.getInstance();
        if (drawing || e == mc.player || e.isPassenger() || road() == null) return;
        long now = e.level().getGameTime();
        float partial = event.getPartialTick();
        Vec3 is = e.getPosition(partial);
        Stuck s = STUCK.get(e.getId());
        if (s == null || s.until < now || s.at.distanceToSqr(is) > 36) {
            s = new Stuck(is, now + 5 + e.level().random.nextInt(16));
            STUCK.put(e.getId(), s);
        }
        Vec3 off = s.at.subtract(is);
        event.getPoseStack().translate(off.x, off.y, off.z);                      // the dispatcher takes it back itself
    }

    /** A name would shine through the haze. */
    @SubscribeEvent
    public static void onName(RenderNameTagEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (gone <= 0 || mc.player == null) return;
        if (event.getEntity() == mc.player || event.getEntity().distanceTo(mc.player) > FAR - 5) event.setCanRender(TriState.FALSE);
    }

    /** The road is a ring, so one sees oneself at its other end. */
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (gone < 0.9f || event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me == null || me.isInvisible() || mc.getCameraEntity() != me) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 eye = event.getCamera().getPosition(), at = me.getPosition(partial), look = new Vec3(event.getCamera().getLookVector());
        var entities = mc.getEntityRenderDispatcher();
        var buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = new PoseStack();                                          // the view is turned already at this stage
        boolean back = rounds >= LOOKS_BACK && me.level().getGameTime() % 140 < 24;
        float head = me.yHeadRot, headBefore = me.yHeadRotO;
        drawing = true;
        entities.setRenderShadow(false);
        try {
            if (back) {
                me.yHeadRot = me.yBodyRot + 165;
                me.yHeadRotO = me.yBodyRotO + 165;
            }
            for (int i = 0; i < 4; i++) {
                Vec3 there = new Vec3(i == 0 ? 1 : i == 1 ? -1 : 0, 0, i == 2 ? 1 : i == 3 ? -1 : 0);
                if (there.dot(look) < 0.35) continue;
                Vec3 off = at.add(there.scale(FoolFates.LOOP)).subtract(eye);
                entities.render(me, off.x, off.y, off.z, Mth.lerp(partial, me.yRotO, me.getYRot()), partial, pose, buffers, entities.getPackedLightCoords(me, partial));
            }
            buffers.endBatch();
        } finally {
            me.yHeadRot = head;
            me.yHeadRotO = headBefore;
            entities.setRenderShadow(mc.options.entityShadows().get());
            drawing = false;
        }
    }
}
