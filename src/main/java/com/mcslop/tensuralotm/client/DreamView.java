package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.client.CastleScenery.Frame;
import com.mcslop.tensuralotm.link.BehindTheDoor;
import com.mcslop.tensuralotm.link.BehindTheDoor.State;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.util.TriState;
import org.jetbrains.annotations.Nullable;

/**
 * What is seen behind the Door of Light (link/BehindTheDoor): bluish-black fog without end, the pale cocoons of those who
 * still sleep there on their black threads, nine warm lights that are the dreamer's memories, and the will of the Celestial
 * Worthy, who wears the dreamer's own face. The closer they are to slipping away, the closer the fog.
 */
public final class DreamView {
    private DreamView() {}

    private static final ResourceLocation BANK = TensuraLotm.id("textures/misc/gray_fog.png"), PUFF = TensuraLotm.id("textures/misc/fog_puff.png");
    private static final float FLOOR = (float) BehindTheDoor.FLOOR;
    private static final GateModel DOOR = new GateModel("door");

    @Nullable
    private static State state;
    @Nullable
    private static Shade shade;
    private static float door;
    private static int memory, told;

    /** The dreamer as they were before the first potion. It is only drawn; nothing of it is in the world. */
    private static final class Shade extends RemotePlayer {
        Vec3 was, is;

        Shade(ClientLevel level, com.mojang.authlib.GameProfile face, Vec3 at) {
            super(level, face);
            was = is = at;
        }
    }

    public static void accept(State s) {
        if (s.found() > 0 && (state == null || s.found() > state.found())) {
            memory = s.found();
            told = 0;
        }
        state = s.found() < 0 ? null : s;
        if (state == null) leave();
    }

    public static void leave() {
        state = null;
        shade = null;
        door = 0;
        memory = 0;
    }

    private static boolean here() {
        var level = Minecraft.getInstance().level;
        return level != null && level.dimension() == BehindTheDoor.WORLD;
    }

    // ---- time ---------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!here() || mc.player == null) {
            if (state != null || shade != null) leave();
            return;
        }
        State s = state;
        if (s == null || mc.isPaused()) return;
        told++;
        if (s.found() >= BehindTheDoor.MEMORIES) door = Math.min(1, door + 0.02f);
        if (shade == null || shade.level() != mc.level) shade = new Shade(mc.level, mc.player.getGameProfile(), s.shade());
        Shade it = shade;
        it.was = it.is;
        it.is = it.is.distanceTo(s.shade()) > 5 ? s.shade() : it.is.lerp(s.shade(), 0.5);
        if (it.was.distanceTo(it.is) > 5) it.was = it.is;
        float yaw = (float) (Mth.atan2(mc.player.getZ() - it.is.z, mc.player.getX() - it.is.x) * Mth.RAD_TO_DEG) - 90;
        it.tickCount++;
        it.setPos(it.is);
        it.xo = it.xOld = it.was.x;
        it.yo = it.yOld = it.was.y;
        it.zo = it.zOld = it.was.z;
        it.yRotO = it.yBodyRotO = it.yHeadRotO = it.getYRot();
        it.setYRot(yaw);
        it.yBodyRot = it.yHeadRot = yaw;
        it.walkAnimation.update(s.gathered() ? Math.min(1, (float) it.was.distanceTo(it.is) * 4) : 0, 0.4f);

        long time = mc.level.getGameTime();
        double far = it.is.distanceTo(mc.player.position());
        if (s.gathered() && far < 20 && time % Math.max(6, (int) (far * 1.6)) == 0) sound(SoundEvents.WARDEN_HEARTBEAT, 1.1 - far / 22, 0.7);
        if (door > 0.5f && time % 40 == 0) sound(ModSounds.DOOR_COIL.get(), 0.6, 0.9);
    }

    private static void sound(SoundEvent sound, double volume, double pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, (float) pitch, (float) volume));
    }

    // ---- the fog ---------------------------------------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onFog(ViewportEvent.RenderFog event) {
        if (!here()) return;
        float self = state == null ? 100 : state.self();
        event.setNearPlaneDistance(1);
        event.setFarPlaneDistance(18 + 0.22f * self + 14 * door);
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (!here()) return;
        event.setRed(0.035f);
        event.setGreen(0.045f);
        event.setBlue(0.095f);
    }

    /** Nobody needs to be told whose face it is. */
    @SubscribeEvent
    public static void onName(RenderNameTagEvent event) {
        if (event.getEntity() instanceof Shade) event.setCanRender(TriState.FALSE);
    }

    /** What they remember, in as many lines as it takes. */
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (memory == 0 || told > 110 || !here() || mc.player == null) return;
        float t = told + event.getPartialTick().getGameTimeDeltaPartialTick(true), shown = Mth.clamp(Math.min(t / 10, (110 - t) / 25), 0, 1);
        if (shown < 0.05f) return;
        GuiGraphics g = event.getGuiGraphics();
        var lines = mc.font.split(Component.translatable("tensuralotm.door_dream.memory." + memory, mc.player.getGameProfile().getName()), (int) (g.guiWidth() * 0.62f / 1.5f));
        g.pose().pushPose();
        g.pose().translate(g.guiWidth() / 2f, g.guiHeight() * 0.27f, 0);
        g.pose().scale(1.5f, 1.5f, 1);
        for (int i = 0; i < lines.size(); i++) g.drawCenteredString(mc.font, lines.get(i), 0, i * 11, (int) (shown * 255) << 24 | 0xffdf9a);
        g.pose().popPose();
    }

    // ---- drawing --------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (!here()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) CutsceneView.sky(0.035f, 0.045f, 0.095f, 1);
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) body(event, partial);
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Frame f = CastleScenery.frame(event);
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        if (door > 0) {
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            DOOR.draw(f, 0, FLOOR + 3, 0, door, 10, true);
        }
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        CastleScenery.fogShader();
        RenderSystem.setShaderTexture(0, BANK);
        BufferBuilder b = CastleScenery.begin();
        mist(b, f);
        CastleScenery.end(b);
        RenderSystem.setShaderTexture(0, PUFF);
        b = CastleScenery.begin();
        cocoons(b, f);
        puffs(b, f);
        smoke(b, f, partial);
        CastleScenery.end(b);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        b = CastleScenery.begin();
        lights(b, f);
        eyes(b, f, partial);
        if (door > 0) shine(b, f);
        CastleScenery.end(b);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void body(RenderLevelStageEvent event, float partial) {
        if (shade == null || state == null || !state.gathered()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 at = shade.was.lerp(shade.is, partial), cam = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        PoseStack pose = new PoseStack();
        mc.getEntityRenderDispatcher().render(shade, at.x - cam.x, at.y - cam.y, at.z - cam.z, shade.getYRot(), partial, pose, buffers, LightTexture.pack(5, 0));
        buffers.endBatch();
    }

    private static float seen(float distance, float from, float over) {
        return 1 - Mth.clamp((distance - from) / over, 0, 1);
    }

    /** Sheets of dark blue over the floor. */
    private static void mist(BufferBuilder b, Frame f) {
        int cell = 8, half = 6, cx = Mth.floor(f.x() / cell), cz = Mth.floor(f.z() / cell);
        for (int l = 0; l < 4; l++) {
            float y = FLOOR + 0.1f + 0.42f * l * (1 + 0.3f * l), scale = 1f / (20 + 6 * l), du = f.time() * 0.005f * (l % 2 == 0 ? 1 : -1) + l * 0.37f, dv = f.time() * 0.003f * (l % 3 == 0 ? 1 : -1) + l * 0.6f;
            float edge = Mth.clamp((float) Math.abs(f.y() - y) / 0.6f, 0, 1), alpha = (0.85f - 0.17f * l) * edge;
            for (int i = -half; i < half; i++) for (int j = -half; j < half; j++) {
                for (int[] c : new int[][]{{0, 0}, {0, 1}, {1, 1}, {1, 0}}) {
                    float x = (cx + i + c[0]) * cell, z = (cz + j + c[1]) * cell;
                    b.addVertex((float) (x - f.x()), (float) (y - f.y()), (float) (z - f.z())).setUv(x * scale + du, z * scale + dv)
                            .setColor(0.20f, 0.25f, 0.42f, alpha * seen(f.distance(x, y, z), 12, 30));
                }
            }
        }
    }

    private static void puffs(BufferBuilder b, Frame f) {
        for (int i = 0; i < 60; i++) {
            float r1 = CastleScenery.hash(i, 1), r2 = CastleScenery.hash(i, 2), r3 = CastleScenery.hash(i, 3);
            double box = 64, x = wrap(r1 * box + f.time() * (0.2f + 0.3f * r3), f.x(), box), z = wrap(r2 * box - f.time() * 0.2f * r3, f.z(), box);
            float y = FLOOR + 1 + 9 * r3, size = 5 + 7 * r2, d = f.distance(x, y, z), near = Mth.clamp((d - size * 0.6f) / 6f, 0, 1);
            CastleScenery.sprite(b, f, x, y, z, size, size * 0.6f, r1 * 6.28f, 0.09f, 0.11f, 0.20f, 0.42f * near * seen(d, 20, 12));
        }
    }

    private static double wrap(double at, double viewer, double box) {
        return viewer - box / 2 + Mth.positiveModulo(at - viewer + box / 2, box);
    }

    /** Those who were taken along and never woke. Three of the cocoons are empty. */
    private static void cocoons(BufferBuilder b, Frame f) {
        for (int i = 0; i < 64; i++) {
            float a = i * 2.39996f, r = 9 + 7.4f * (float) Math.sqrt(i) + 2 * CastleScenery.hash(i, 5), x = Mth.cos(a) * r, z = Mth.sin(a) * r;
            float y = FLOOR + 3.2f + 5.5f * CastleScenery.hash(i, 6), d = f.distance(x, y, z), sway = 0.22f * Mth.sin(f.time() * 0.45f + i * 1.7f);
            float shown = seen(d, 12, 26) * Mth.clamp((d - 1) / 2, 0, 1);
            if (shown <= 0.01f) continue;
            CastleScenery.line(b, f, x, y + 22, z, x + sway, y + 1.9f, z + sway, 0.12f, 0.005f, 0.005f, 0.01f, 0.95f * shown);
            boolean empty = i == 2 || i == 7 || i == 16;
            if (empty) {
                for (int s = -2; s <= 2; s++) {
                    CastleScenery.line(b, f, x + sway, y + 1.9f, z + sway, x + sway + 0.3f * s, y - 0.6f - 0.7f * CastleScenery.hash(i + s, 7), z + sway + 0.25f * s, 0.34f, 0.42f, 0.46f, 0.58f, 0.6f * shown);
                }
                continue;
            }
            float breath = 1 + 0.03f * Mth.sin(f.time() * 1.1f + i);
            CastleScenery.sprite(b, f, x + sway, y, z + sway, 2.5f * breath, 5.2f, 0, 0.36f, 0.42f, 0.58f, 0.55f * shown);
            CastleScenery.sprite(b, f, x + sway, y, z + sway, 1.7f * breath, 4.3f, 0, 0.62f, 0.68f, 0.82f, 0.75f * shown);
            CastleScenery.sprite(b, f, x + sway, y + 0.75f, z + sway, 0.5f, 0.55f, 0, 0.07f, 0.08f, 0.14f, 0.62f * shown);        // who sleeps in it
            CastleScenery.sprite(b, f, x + sway, y - 0.35f, z + sway, 0.62f, 2.1f, 0, 0.07f, 0.08f, 0.14f, 0.55f * shown);
        }
    }

    private static void lights(BufferBuilder b, Frame f) {
        if (state == null) return;
        int i = 0;
        for (Vec3 l : state.lights()) {
            float pulse = 0.85f + 0.15f * Mth.sin(f.time() * 2.2f + i++), d = f.distance(l.x, l.y, l.z), far = 0.35f + 0.65f * seen(d, 10, 45);
            float y = (float) l.y + 0.12f * Mth.sin(f.time() * 1.3f + i);
            CastleScenery.line(b, f, (float) l.x, FLOOR, (float) l.z, (float) l.x, FLOOR + 17, (float) l.z, 1.1f, 1f, 0.66f, 0.28f, 0.30f * far * pulse);
            CastleScenery.line(b, f, (float) l.x, FLOOR, (float) l.z, (float) l.x, FLOOR + 12, (float) l.z, 0.3f, 1f, 0.86f, 0.6f, 0.45f * far * pulse);
            CastleScenery.sprite(b, f, l.x, y, l.z, 4.6f * pulse, 4.6f * pulse, 0, 1f, 0.62f, 0.25f, 0.5f * far);
            CastleScenery.sprite(b, f, l.x, y, l.z, 1.3f, 1.3f, 0, 1f, 0.85f, 0.55f, far);
            CastleScenery.sprite(b, f, l.x, y, l.z, 0.6f, 0.6f, 0, 1f, 1f, 0.9f, far);
            for (int k = 0; k < 6; k++) {                                       // motes that rise from it
                float life = Mth.frac(f.time() * 0.3f + k / 6f), a = k * 1.05f + f.time() * 0.6f;
                CastleScenery.sprite(b, f, l.x + Mth.cos(a) * 0.8f, y - 0.6f + 2.4f * life, l.z + Mth.sin(a) * 0.8f, 0.16f, 0.16f, 0, 1f, 0.8f, 0.45f, Mth.sin(life * Mth.PI) * far);
            }
        }
    }

    /** It comes out of the fog, and the fog never quite lets go of it. */
    private static void smoke(BufferBuilder b, Frame f, float partial) {
        if (shade == null || state == null) return;
        Vec3 at = shade.was.lerp(shade.is, partial);
        float thick = state.gathered() ? 0.5f : 0.9f;
        for (int i = 0; i < 16; i++) {
            float life = Mth.frac(f.time() * 0.5f + i / 16f), a = i * 2.4f + f.time() * 0.8f, r = state.gathered() ? 0.35f + 0.5f * life : 1.6f * (1 - life);
            CastleScenery.sprite(b, f, at.x + Mth.cos(a) * r, at.y + 0.2 + 1.9f * life, at.z + Mth.sin(a) * r, 1.1f, 1.1f, a, 0.02f, 0.025f, 0.06f, thick * Mth.sin(life * Mth.PI));
        }
    }

    private static void eyes(BufferBuilder b, Frame f, float partial) {
        if (shade == null || state == null || !state.gathered()) return;
        Vec3 at = shade.was.lerp(shade.is, partial);
        float yaw = shade.getYRot() * Mth.DEG_TO_RAD, fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        for (int side = -1; side <= 1; side += 2) {
            double x = at.x + fx * 0.27 + fz * 0.115 * side, z = at.z + fz * 0.27 - fx * 0.115 * side, y = at.y + 1.63;
            CastleScenery.sprite(b, f, x, y, z, 0.42f, 0.42f, 0, 0.35f, 0.5f, 1f, 0.6f);
            CastleScenery.sprite(b, f, x, y, z, 0.14f, 0.14f, 0, 0.9f, 0.95f, 1f, 1f);
        }
    }

    /** The Door's light, which is also what shows the way to it. */
    private static void shine(BufferBuilder b, Frame f) {
        float pulse = (0.85f + 0.15f * Mth.sin(f.time() * 0.8f)) * door;
        CastleScenery.line(b, f, 0, FLOOR, 0, 0, FLOOR + 60, 0, 9, 0.45f, 0.6f, 1f, 0.22f * pulse);
        CastleScenery.line(b, f, 0, FLOOR, 0, 0, FLOOR + 60, 0, 3, 0.7f, 0.82f, 1f, 0.28f * pulse);
        CastleScenery.sprite(b, f, -1.5, FLOOR + 12, 0, 26, 32, 0, 0.62f, 0.74f, 1f, 0.32f * pulse);
        for (int i = 0; i < 50; i++) {
            float life = Mth.frac(f.time() * (0.05f + 0.06f * CastleScenery.hash(i, 8)) + CastleScenery.hash(i, 9)), side = CastleScenery.hash(i, 10) * 2 - 1, size = 0.1f + 0.16f * CastleScenery.hash(i, 11);
            CastleScenery.sprite(b, f, -1 - 11 * life, FLOOR + 3 + 14 * CastleScenery.hash(i, 12), side * (4 + 5 * life), size, size, 0, 0.85f, 0.92f, 1f, Mth.sin(life * Mth.PI) * door);
        }
    }
}
