package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.link.DoorGifts;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Whoever the castle's owner looks at through the Door of Light (link/DoorGifts) stands in its light, however far away
 * they really are, and the Spirit Body Threads run from the owner's fingers to them, more of them the longer it takes.
 */
final class DoorSight {
    private DoorSight() {}

    /** Before the Door, at the top of its steps. */
    private static final float X = 33.4f, Y = -56.2f, Z = 0.5f, TALL = 3.4f;

    private static UUID who;
    private static CompoundTag looks;
    private static LivingEntity figure;
    private static float shown;

    /** Its own figure, made from what the server told: the real one is in a world this client does not have. */
    private static void find(Minecraft mc, DoorGifts.Sight s) {
        if (s.who().equals(who) && looks == s.looks()) return;
        who = s.who();
        looks = s.looks();
        figure = null;
        try {
            if (s.kind().equals("minecraft:player")) {
                figure = new RemotePlayer(mc.level, new GameProfile(who, looks.getString("tensuralotm_name")));
                figure.setUUID(who);
            } else {
                Entity e = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(s.kind())).create(mc.level);
                if (e instanceof LivingEntity living) {
                    if (looks.contains("Pos")) living.load(looks);
                    figure = living;
                }
            }
        } catch (RuntimeException ex) {                                      // some creatures cannot be made from afar
            TensuraLotm.LOGGER.warn("{} cannot be shown in the Door of Light", s.kind(), ex);
            figure = null;
        }
        if (figure == null) return;
        figure.setPos(X, Y, Z);
        figure.deathTime = figure.hurtTime = 0;
        figure.setCustomNameVisible(false);
    }

    static void draw(CastleScenery.Frame f) {
        Minecraft mc = Minecraft.getInstance();
        DoorGifts.Sight s = DoorGifts.clientSight;
        LocalPlayer me = mc.player;
        if (s != null && mc.level != null) find(mc, s);
        shown = Mth.clamp(shown + (s != null ? 0.03f : -0.06f) * mc.getTimer().getRealtimeDeltaTicks(), 0f, 1f);
        if (shown <= 0f) {
            if (s == null) {
                who = null;
                looks = null;
                figure = null;
            }
            return;
        }
        if (me == null) return;
        float pulse = 0.85f + 0.15f * Mth.sin(f.time() * 1.7f);
        glow(() -> {
            BufferBuilder b = CastleScenery.begin();
            CastleScenery.sprite(b, f, X + 0.5, Y + TALL / 2, Z, 6.5f, 7.5f, 0, 0.35f, 0.48f, 0.95f, 0.55f * shown * pulse);
            CastleScenery.sprite(b, f, X + 0.4, Y + TALL / 2, Z, 3.4f, 5.2f, 0, 0.62f, 0.72f, 1f, 0.45f * shown * pulse);
            CastleScenery.end(b);
        });
        if (figure != null) stand(mc, f);
        if (s != null && s.held() >= 0) threads(me, f, s.held());
        ready();                                                             // as CastleScenery left it
    }

    private static void stand(Minecraft mc, CastleScenery.Frame f) {
        int age = (int) (f.time() * 20);
        figure.tickCount = age;
        figure.setYRot(90);                                                  // it looks out of the Door, to the west
        figure.yRotO = figure.yBodyRot = figure.yBodyRotO = figure.yHeadRot = figure.yHeadRotO = 90;
        figure.setXRot(0);
        figure.xRotO = 0;
        float size = Mth.clamp(TALL / Math.max(0.3f, figure.getBbHeight()), 0.25f, 2.2f) * (0.6f + 0.4f * shown);
        PoseStack pose = new PoseStack();
        pose.translate(X - f.x(), Y + 0.08 * Mth.sin(f.time()) - f.y(), Z - f.z());
        pose.mulPose(Axis.YP.rotationDegrees(5f * Mth.sin(f.time() * 0.7f)));
        pose.scale(size, size, size);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        var buffers = mc.renderBuffers().bufferSource();
        var dispatcher = mc.getEntityRenderDispatcher();
        boolean shadow = mc.options.entityShadows().get();
        try {
            dispatcher.setRenderShadow(false);
            dispatcher.getRenderer(figure).render(figure, 90, 1f, pose, buffers, LightTexture.FULL_BRIGHT);
            buffers.endBatch();
        } catch (RuntimeException ex) {
            TensuraLotm.LOGGER.warn("{} cannot be drawn in the Door of Light", figure.getType(), ex);
            figure = null;
        } finally {
            dispatcher.setRenderShadow(shadow);
        }
    }

    /** Black threads with a cold gleam, from the owner's right hand to the one in the Door. */
    private static void threads(LocalPlayer me, CastleScenery.Frame f, float held) {
        float yaw = me.getYRot() * Mth.DEG_TO_RAD;
        Vec3 eye = new Vec3(Mth.lerp(0.5, me.xo, me.getX()), me.getY() + 1.15, Mth.lerp(0.5, me.zo, me.getZ()));
        Vec3 hand = eye.add(-Mth.sin(yaw) * 0.5 - Mth.cos(yaw) * 0.4, 0, Mth.cos(yaw) * 0.5 - Mth.sin(yaw) * 0.4);
        int count = 3 + Math.round(9 * held);
        for (int pass = 0; pass < 2; pass++) {
            boolean light = pass == 1;
            Runnable lines = () -> {
                BufferBuilder b = CastleScenery.begin();
                for (int i = 0; i < count; i++) {
                    double up = Y + TALL * (0.12 + 0.85 * CastleScenery.hash(i, 11)), side = Z + 1.5 * (CastleScenery.hash(i, 12) - 0.5);
                    double sag = 0.10 + 0.22 * Math.sin(f.time() * 1.3 + i * 2.1);
                    Vec3 from = hand, to = new Vec3(X - 0.25, up, side);
                    float reach = Mth.clamp(held * 14 - i + 2.5f, 0f, 1f);
                    Vec3 last = from;
                    for (int k = 1; k <= 10; k++) {
                        float t = k / 10f * reach;
                        Vec3 at = from.lerp(to, t).add(0, -sag * Math.sin(Math.PI * t) * (1 - held * 0.8), 0.06 * Math.sin(f.time() * 5 + i + k));
                        if (light) {
                            float run = (float) Math.pow(0.5 + 0.5 * Math.sin(f.time() * 4 - k * 0.8 + i * 1.7), 4);
                            CastleScenery.line(b, f, (float) last.x, (float) last.y, (float) last.z, (float) at.x, (float) at.y, (float) at.z, 0.035f, 0.55f, 0.50f, 1f, 0.35f + 0.65f * run);
                        } else {
                            CastleScenery.line(b, f, (float) last.x, (float) last.y, (float) last.z, (float) at.x, (float) at.y, (float) at.z, 0.10f, 0.03f, 0.02f, 0.06f, 0.85f);
                        }
                        last = at;
                    }
                }
                CastleScenery.end(b);
            };
            if (light) glow(lines);
            else {
                ready();
                RenderSystem.defaultBlendFunc();
                lines.run();
            }
        }
    }

    private static void ready() {
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        CastleScenery.fogShader();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.setShaderTexture(0, TensuraLotm.id("textures/misc/fog_puff.png"));
    }

    private static void glow(Runnable draw) {
        ready();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        draw.run();
        RenderSystem.defaultBlendFunc();
    }
}
