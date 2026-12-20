package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.BridgeConfig;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.CastleDivination;
import com.mcslop.tensuralotm.link.CastleFogSync;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.List;

/**
 * The Sefirah Castle as the novel has it, over LOTM's hall: an endless gray fog that lies thick on the floor, drifts in
 * banks and hides the distance (the master sees farther through it, the farther the higher their Sequence); crimson stars
 * in it, one for each person in the world; a constellation shining on the back of every chair; and behind the master's chair
 * the Door of Light (CastleGate), from which the fog pours. From Sequence 4 its master sees the cocoons that hang around it, three of them broken.
 * All of it is drawn here and costs the server nothing but one small packet a second (CastleFogSync.Sky).
 */
public final class CastleScenery {
    private static final ResourceLocation BANK = TensuraLotm.id("textures/misc/gray_fog.png");
    private static final ResourceLocation PUFF = TensuraLotm.id("textures/misc/fog_puff.png");
    /** The top of the hall's floor. */
    private static final float FLOOR = -60f;
    private static final int PUFFS = 110;

    /** Ours keeps the faintest parts of the fog, which vanilla's drops (that gives every puff a hard rim). */
    private static net.minecraft.client.renderer.ShaderInstance shader;

    public static void registerShaders(net.neoforged.neoforge.client.event.RegisterShadersEvent event) {
        try {
            event.registerShader(new net.minecraft.client.renderer.ShaderInstance(event.getResourceProvider(), TensuraLotm.id("gray_fog"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
            event.registerShader(new net.minecraft.client.renderer.ShaderInstance(event.getResourceProvider(), TensuraLotm.id("castle_gate"),
                    DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL), loaded -> GateModel.shader = loaded);
        } catch (java.io.IOException ex) {
            TensuraLotm.LOGGER.warn("The castle's fog falls back to vanilla's shader: {}", ex.toString());
        }
    }

    private static SoundInstance hum;
    /** How far the sights have come out of the fog since the viewer arrived, 0 to 1. */
    private static float shown;

    private static boolean inCastle() {
        var level = Minecraft.getInstance().level;
        return level != null && level.dimension() == CastleFogSync.CASTLE;
    }

    private static float thickness() {
        return BridgeConfig.CASTLE_FOG.get().floatValue();
    }

    /** The master's Sequence (10 without one), or -1 for a guest. */
    private static int sequence() {
        return CastleFogSync.clientSky.sequence();
    }

    public static void leave() {
        CastleFogSync.clientSky = new CastleFogSync.Sky(-1, List.of());
        if (hum != null) Minecraft.getInstance().getSoundManager().stop(hum);
        hum = null;
        CastleGate.leave();
        shown = 0;
    }

    // ---- the fog itself -------------------------------------------------------------------------------------------------
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onFog(ViewportEvent.RenderFog event) {
        float thick = thickness();
        if (thick <= 0 || event.getType() != FogType.NONE || !inCastle()) return;
        if (event.getCamera().getEntity() instanceof net.minecraft.world.entity.LivingEntity e
                && (e.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || e.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS))) return;
        int sequence = sequence();
        float sight = sequence < 0 ? 44 : 52 + 6 * Math.max(0, 9 - sequence);
        float breath = 1f + 0.05f * Mth.sin(net.minecraft.Util.getMillis() % 1_000_000L / 4200f);
        float far = sight * breath / Math.max(0.3f, thick);
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), far * 0.03f));
        event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), far));
        event.setFogShape(FogShape.SPHERE);
        event.setCanceled(true);                                              // NeoForge: only then are the distances used
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (thickness() <= 0 || !inCastle()) return;
        event.setRed(0.47f);
        event.setGreen(0.485f);
        event.setBlue(0.52f);
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        boolean on = inCastle() && BridgeConfig.CASTLE_SIGHTS.get();
        if (!on) {
            if (hum != null || shown > 0) leave();
            return;
        }
        float before = shown;
        shown = Math.min(1f, shown + 0.0085f);
        if (sequence() >= 0) CastleGate.tick(before, shown);
        var sounds = Minecraft.getInstance().getSoundManager();
        if (hum == null || !sounds.isActive(hum) && Minecraft.getInstance().level.getGameTime() % 40 == 0) {
            hum = new SimpleSoundInstance(SoundEvents.AMBIENT_SOUL_SAND_VALLEY_LOOP.value().getLocation(), SoundSource.AMBIENT, 0.35f, 0.6f,
                    RandomSource.create(), true, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
            sounds.play(hum);
        }
    }

    // ---- the Door -------------------------------------------------------------------------------------------------------
    private static boolean beforeTheDoor() {
        var player = Minecraft.getInstance().player;
        if (player == null || !inCastle() || sequence() < 0 || !BridgeConfig.CASTLE_SIGHTS.get()) return false;
        Vec3 way = CastleDivination.DOOR.subtract(player.getEyePosition());
        return player.position().distanceTo(CastleDivination.DOOR) <= CastleDivination.DOOR_REACH && way.normalize().dot(player.getViewVector(1f)) > 0.88;
    }

    @SubscribeEvent
    public static void onUse(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND || !beforeTheDoor()) return;
        PacketDistributor.sendToServer(new CastleDivination.Ask("door", "", "", ""));
        event.setSwingHand(true);
        event.setCanceled(true);
    }

    // ---- drawing ----------------------------------------------------------------------------------------------------------
    /** One frame: where the camera is, and which ways are its right and up, to turn sprites to it. */
    record Frame(double x, double y, double z, Vector3f right, Vector3f up, float time) {
        float distance(double px, double py, double pz) {
            double dx = px - x, dy = py - y, dz = pz - z;
            return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    static BufferBuilder begin() {
        return Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
    }

    static void end(BufferBuilder buffer) {
        MeshData mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    static void fogShader() {
        RenderSystem.setShader(() -> shader != null ? shader : GameRenderer.getPositionTexColorShader());
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        boolean early = event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
        if (!early && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !inCastle()) return;
        Minecraft mc = Minecraft.getInstance();
        boolean sights = BridgeConfig.CASTLE_SIGHTS.get();
        Frame f = frame(event);
        float time = f.time;
        if (early) {
            if (sights) CastleGate.early();
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        fogShader();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        if (sights) {
            RenderSystem.setShaderTexture(0, PUFF);
            if (sequence() >= 0) {
                RenderSystem.defaultBlendFunc();
                BufferBuilder dark = begin();
                cocoons(dark, f);
                end(dark);
            }
            CastleGate.late(f, shown, sequence(), sequence() >= 0 && sequence() <= BridgeConfig.CASTLE_DOOR_SEQUENCE.get() && beforeTheDoor());
            if (sequence() >= 0) DoorSight.draw(f);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.setShaderTexture(0, PUFF);
            BufferBuilder light = begin();
            chairs(light, f);
            stars(light, f);
            end(light);
        }
        RenderSystem.defaultBlendFunc();
        float thick = thickness();
        if (thick > 0) {
            RenderSystem.setShaderTexture(0, BANK);
            BufferBuilder banks = begin();
            banks(banks, f, thick);
            end(banks);
            RenderSystem.setShaderTexture(0, PUFF);
            BufferBuilder puffs = begin();
            puffs(puffs, f, thick, sights && sequence() >= 0);
            end(puffs);
        }
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        if (sights && sequence() >= 0) names(mc, f);
    }

    /** Sheets of fog low over the floor, each drifting its own way, around the viewer. */
    private static void banks(BufferBuilder b, Frame f, float thick) {
        float[] heights = {0.12f, 0.45f, 0.95f, 1.6f, 2.6f}, strength = {0.95f, 0.8f, 0.62f, 0.42f, 0.26f};
        int cell = 8, half = 9;
        int cx = Mth.floor(f.x / cell), cz = Mth.floor(f.z / cell);
        for (int l = 0; l < heights.length; l++) {
            float y = FLOOR + heights[l] + 0.12f * Mth.sin(f.time * 0.22f + l * 1.9f);
            float scale = 1f / (22f + 7f * l), du = f.time * 0.0042f * (l % 2 == 0 ? 1 : -1) + l * 0.37f, dv = f.time * 0.0031f * (l % 3 == 0 ? 1 : -0.7f) + l * 0.61f;
            // a sheet seen edge on, right at eye height, would be a hard line
            float edge = Mth.clamp((float) Math.abs(f.y - y) / 0.6f, 0f, 1f);
            for (int i = -half; i < half; i++) for (int j = -half; j < half; j++) {
                float x0 = (cx + i) * cell, z0 = (cz + j) * cell;
                bank(b, f, x0, y, z0, scale, du, dv, strength[l] * thick * edge, cell * half);
                bank(b, f, x0, y, z0 + cell, scale, du, dv, strength[l] * thick * edge, cell * half);
                bank(b, f, x0 + cell, y, z0 + cell, scale, du, dv, strength[l] * thick * edge, cell * half);
                bank(b, f, x0 + cell, y, z0, scale, du, dv, strength[l] * thick * edge, cell * half);
            }
        }
    }

    private static void bank(BufferBuilder b, Frame f, float x, float y, float z, float scale, float du, float dv, float alpha, float reach) {
        float fade = 1f - Mth.clamp((f.distance(x, y, z) - reach * 0.45f) / (reach * 0.5f), 0f, 1f);
        b.addVertex((float) (x - f.x), (float) (y - f.y), (float) (z - f.z)).setUv(x * scale + du, z * scale + dv).setColor(0.76f, 0.78f, 0.83f, Mth.clamp(alpha * fade, 0f, 1f));
    }

    /** Great soft puffs that drift through the hall, and, for its master, the fog that pours from the Door. */
    private static void puffs(BufferBuilder b, Frame f, float thick, boolean pouring) {
        float box = 84;
        for (int i = 0; i < PUFFS; i++) {
            float r1 = hash(i, 1), r2 = hash(i, 2), r3 = hash(i, 3), r4 = hash(i, 4);
            double x = around(r1 * box + f.time * (0.16f + 0.24f * r3), f.x, box), z = around(r2 * box + f.time * 0.14f * (r4 - 0.5f), f.z, box);
            float y = FLOOR + 0.6f + 15f * r3 * r3 + 0.5f * Mth.sin(f.time * 0.2f + i);
            float size = 4.5f + 7f * r4, d = f.distance(x, y, z);
            float near = Mth.clamp((d - size * 0.6f) / 6f, 0f, 1f), far = 1f - Mth.clamp((d - box * 0.34f) / (box * 0.16f), 0f, 1f);
            float shade = 0.64f + 0.14f * r1;
            sprite(b, f, x, y, z, size, size * 0.62f, r2 * 6.28f + f.time * 0.02f * (r1 - 0.5f), shade, shade + 0.015f, shade + 0.05f, 0.34f * thick * near * far);
        }
        if (!pouring) return;
        Vec3 door = CastleDivination.DOOR;
        for (int i = 0; i < 26; i++) {
            float life = Mth.frac(f.time * 0.07f + hash(i, 11)), side = hash(i, 12) - 0.5f, up = hash(i, 13) - 0.5f;
            double x = door.x - 0.4 - 8.5 * life, z = door.z + side * (6 + 6 * life), y = Math.max(FLOOR + 0.5, door.y + 2 + up * 7 - 6.5 * life * life);
            float size = 1.1f + 3.4f * life, near = Mth.clamp((f.distance(x, y, z) - size * 0.5f) / 3f, 0f, 1f);
            sprite(b, f, x, y, z, size, size * 0.8f, i + f.time * 0.1f, 0.72f, 0.74f, 0.80f, 0.34f * Mth.sin(life * Mth.PI) * near * shown * Math.min(1.5f, thick));
        }
    }

    /** The nearest of a thing's endless copies, one every {@code box} blocks. */
    private static double around(double at, double viewer, double box) {
        return viewer - box / 2 + Mth.positiveModulo(at - viewer + box / 2, box);
    }

    // ---- crimson stars ------------------------------------------------------------------------------------------------------
    /** A star keeps its place for as long as it bears the same name. */
    private static Vec3 starAt(int key) {
        return new Vec3(-26 + 40 * hash(key, 21), -48 + 11 * hash(key, 22), -7.5 + 16 * hash(key, 23));   // over the table, under the vault
    }

    private static int starKey(CastleFogSync.Star star, int index) {
        return star.name().isEmpty() ? 5000 + index : star.name().hashCode();
    }

    private static void stars(BufferBuilder b, Frame f) {
        for (int i = 0; i < 90; i++) {                                         // those too far away to be anyone yet
            float twinkle = 0.35f + 0.3f * Mth.sin(f.time * (0.5f + hash(i, 33)) + i);
            sprite(b, f, -34 + 58 * hash(i, 31), -51 + 18 * hash(i, 34), -13 + 27 * hash(i, 32), 0.34f, 0.34f, 0, 0.62f, 0.10f, 0.13f, twinkle * shown);
        }
        List<CastleFogSync.Star> stars = CastleFogSync.clientSky.stars();
        for (int i = 0; i < stars.size(); i++) {
            CastleFogSync.Star star = stars.get(i);
            int key = starKey(star, i);
            Vec3 at = starAt(key);
            float red = (star.color() >> 16 & 255) / 255f, green = (star.color() >> 8 & 255) / 255f, blue = (star.color() & 255) / 255f;
            float pulse = 0.8f + 0.2f * Mth.sin(f.time * 1.4f + (key & 63));
            sprite(b, f, at.x, at.y, at.z, 4f * pulse, 4f * pulse, 0, red, green * 0.5f, blue * 0.5f, 0.45f * shown);
            sprite(b, f, at.x, at.y, at.z, 1.3f, 1.3f, 0, red, green, blue, 0.95f * shown);
            sprite(b, f, at.x, at.y, at.z, 0.6f, 0.6f, 0, 1f, 0.85f, 0.8f, shown);
            // four thin rays
            sprite(b, f, at.x, at.y, at.z, 5f * pulse, 0.2f, 0, red, green, blue, 0.7f * shown);
            sprite(b, f, at.x, at.y, at.z, 0.2f, 5f * pulse, 0, red, green, blue, 0.7f * shown);
        }
    }

    /** Whose star it is, for the master who looks at it. */
    private static void names(Minecraft mc, Frame f) {
        if (mc.player == null) return;
        List<CastleFogSync.Star> stars = CastleFogSync.clientSky.stars();
        Vec3 eye = new Vec3(f.x, f.y, f.z), look = mc.player.getViewVector(1f);
        int best = -1;
        double bestDot = 0.9965;
        for (int i = 0; i < stars.size(); i++) {
            if (stars.get(i).name().isEmpty()) continue;
            double dot = starAt(starKey(stars.get(i), i)).subtract(eye).normalize().dot(look);
            if (dot > bestDot) {
                bestDot = dot;
                best = i;
            }
        }
        if (best < 0) return;
        CastleFogSync.Star star = stars.get(best);
        Vec3 at = starAt(starKey(star, best));
        float size = 0.0062f * Math.max(8f, f.distance(at.x, at.y, at.z));
        PoseStack pose = new PoseStack();
        pose.translate(at.x - f.x, at.y - f.y, at.z - f.z);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(size, -size, size);
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Font font = mc.font;
        int dark = 0x70100A0C;
        font.drawInBatch(star.name(), -font.width(star.name()) / 2f, 12, 0xFFFFD6CF, false, pose.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, dark, LightTexture.FULL_BRIGHT);
        font.drawInBatch(star.name(), -font.width(star.name()) / 2f, 12, 0xFFFFD6CF, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        if (!star.note().isEmpty()) {
            font.drawInBatch(star.note(), -font.width(star.note()) / 2f, 23, 0xFFC79A94, false, pose.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, dark, LightTexture.FULL_BRIGHT);
            font.drawInBatch(star.note(), -font.width(star.note()) / 2f, 23, 0xFFE0B0A8, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        }
        buffers.endBatch();
    }

    // ---- the chairs -----------------------------------------------------------------------------------------------------------
    /** A constellation of crimson light on each of the twenty chairs' backs; the signs over them are CastleGate's. */
    private static void chairs(BufferBuilder b, Frame f) {
        for (int i = 0; i < 20; i++) {
            float x = -17.5f + 4f * (i % 10);
            boolean north = i < 10;
            if (f.distance(x, -57, north ? -6 : 7) > 70) continue;
            float glow = (0.62f + 0.22f * Mth.sin(f.time * 0.9f + i * 2.1f)) * shown;
            int points = 5 + (int) (hash(i, 41) * 3);
            for (int side = 0; side < 2; side++) {
                float z = north ? side == 0 ? -5.97f : -7.03f : side == 0 ? 6.97f : 8.03f;
                float px = 0, py = 0;
                for (int p = 0; p < points; p++) {
                    float qx = x - 1.1f + 2.2f * hash(i * 16 + p, 42), qy = -57.6f + 2.2f * (p + 0.6f * hash(i * 16 + p, 43)) / points;
                    if (p > 0) line(b, f, px, py, z, qx, qy, z, 0.07f, 0.95f, 0.16f, 0.16f, 0.75f * glow);
                    spot(b, f, qx, qy, z, 0.42f, false, 1f, 0.22f, 0.2f, glow);
                    spot(b, f, qx, qy, z, 0.16f, false, 1f, 0.8f, 0.75f, glow);
                    px = qx;
                    py = qy;
                }
            }
        }
    }

    // ---- around the Door (which CastleGate draws) ---------------------------------------------------------------------------------------------------
    /** Pale cocoons hanging on black threads around the Door; three have burst. Only a demigod's eyes make them out. */
    private static void cocoons(BufferBuilder b, Frame f) {
        if (sequence() > 4) return;
        Vec3 at = CastleDivination.DOOR;
        for (int i = 0; i < 12; i++) {
            boolean left = i % 2 == 0, broken = i == 1 || i == 4 || i == 9;
            int n = i / 2;
            float sway = 0.12f * Mth.sin(f.time * 0.5f + i * 1.3f);
            float x = (float) at.x - 0.7f - 1.15f * n, z = (float) at.z + (left ? -1 : 1) * (5.4f + 0.45f * n + 0.5f * hash(i, 61)), y = (float) at.y - 1.2f + 2.0f * hash(i, 62);
            float d = f.distance(x, y, z), near = Mth.clamp((d - 1f) / 2f, 0f, 1f) * shown;
            line(b, f, x, y + 4.5f, z, x + sway, y + 0.5f, z + sway, 0.05f, 0.02f, 0.02f, 0.03f, 0.9f * near);
            if (broken) {
                for (int s = -1; s <= 1; s++) line(b, f, x + sway, y + 0.5f, z + sway, x + sway + 0.14f * s, y - 0.5f - 0.25f * hash(i + s, 63), z + sway + 0.2f * s, 0.16f, 0.50f, 0.52f, 0.58f, 0.55f * near);
            } else {
                sprite(b, f, x + sway, y - 0.1f, z + sway, 1.5f, 3.1f, 0, 0.80f, 0.83f, 0.90f, 0.95f * near);
                sprite(b, f, x + sway, y - 0.1f, z + sway, 0.5f, 1.5f, 0, 0.16f, 0.17f, 0.22f, 0.38f * near);      // who sleeps inside
            }
        }
    }

    // ---- shapes ---------------------------------------------------------------------------------------------------------------
    /** A sprite turned to the viewer, {@code w} by {@code h} blocks. */
    /** Where the viewer stands and how they hold their head. */
    static Frame frame(RenderLevelStageEvent event) {
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float time = (Minecraft.getInstance().level.getGameTime() % 1_000_000L + event.getPartialTick().getGameTimeDeltaPartialTick(false)) / 20f;
        return new Frame(cam.x, cam.y, cam.z, new Vector3f(camera.getLeftVector()).negate(), new Vector3f(camera.getUpVector()), time);
    }

    static void sprite(BufferBuilder b, Frame f, double x, double y, double z, float w, float h, float roll, float red, float green, float blue, float alpha) {
        if (alpha < 0.004f) return;
        float cos = Mth.cos(roll), sin = Mth.sin(roll), a = Math.min(1f, alpha);
        float ox = (float) (x - f.x), oy = (float) (y - f.y), oz = (float) (z - f.z);
        for (int i = 0; i < 4; i++) {
            float sx = (i == 0 || i == 3 ? -0.5f : 0.5f), sy = (i < 2 ? -0.5f : 0.5f), px = (sx * cos - sy * sin) * w, py = (sx * sin + sy * cos) * h;
            b.addVertex(ox + f.right.x * px + f.up.x * py, oy + f.right.y * px + f.up.y * py, oz + f.right.z * px + f.up.z * py)
                    .setUv(sx + 0.5f, 0.5f - sy).setColor(Mth.clamp(red, 0, 1), Mth.clamp(green, 0, 1), Mth.clamp(blue, 0, 1), a);
        }
    }

    /** A soft spot lying on a wall: one that faces x, or one that faces z. */
    private static void spot(BufferBuilder b, Frame f, float x, float y, float z, float size, boolean facesX, float red, float green, float blue, float alpha) {
        float h = size / 2, dx = facesX ? 0 : h, dz = facesX ? h : 0;
        vertex(b, f, x - dx, y - h, z - dz, 0, 1, red, green, blue, alpha);
        vertex(b, f, x + dx, y - h, z + dz, 1, 1, red, green, blue, alpha);
        vertex(b, f, x + dx, y + h, z + dz, 1, 0, red, green, blue, alpha);
        vertex(b, f, x - dx, y + h, z - dz, 0, 0, red, green, blue, alpha);
    }

    /** A line as wide as {@code width}, turned to the viewer. */
    static void line(BufferBuilder b, Frame f, float x0, float y0, float z0, float x1, float y1, float z1, float width, float red, float green, float blue, float alpha) {
        Vector3f along = new Vector3f(x1 - x0, y1 - y0, z1 - z0);
        Vector3f side = new Vector3f((float) (x0 - f.x), (float) (y0 - f.y), (float) (z0 - f.z)).cross(along);
        if (side.lengthSquared() < 1e-9f) return;
        side.normalize(width / 2);
        // right before the eyes it would cover the view
        float near = Mth.clamp((Math.min(f.distance((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), Math.min(f.distance(x0, y0, z0), f.distance(x1, y1, z1))) - 0.7f) / 2.5f, 0f, 1f);
        alpha *= near;
        // the sprite's bright middle column, so the line is soft across and even along
        vertex(b, f, x0 - side.x, y0 - side.y, z0 - side.z, 0.2f, 0.5f, red, green, blue, alpha);
        vertex(b, f, x1 - side.x, y1 - side.y, z1 - side.z, 0.2f, 0.5f, red, green, blue, alpha);
        vertex(b, f, x1 + side.x, y1 + side.y, z1 + side.z, 0.8f, 0.5f, red, green, blue, alpha);
        vertex(b, f, x0 + side.x, y0 + side.y, z0 + side.z, 0.8f, 0.5f, red, green, blue, alpha);
    }

    private static void quad(BufferBuilder b, Frame f, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3,
                             float red, float green, float blue, float alpha) {
        vertex(b, f, x0, y0, z0, 0.4f, 0.4f, red, green, blue, alpha);
        vertex(b, f, x1, y1, z1, 0.6f, 0.4f, red, green, blue, alpha);
        vertex(b, f, x2, y2, z2, 0.6f, 0.6f, red, green, blue, alpha);
        vertex(b, f, x3, y3, z3, 0.4f, 0.6f, red, green, blue, alpha);
    }

    private static void vertex(BufferBuilder b, Frame f, float x, float y, float z, float u, float v, float red, float green, float blue, float alpha) {
        b.addVertex((float) (x - f.x), (float) (y - f.y), (float) (z - f.z)).setUv(u, v).setColor(red, green, blue, Mth.clamp(alpha, 0f, 1f));
    }

    static float hash(int i, int salt) {
        long h = i * 0x9E3779B97F4A7C15L + salt * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        h *= 0x7FB5D329728EA185L;
        h ^= h >>> 27;
        return (h >>> 40) / (float) (1L << 24);
    }

    private CastleScenery() {}
}
