package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.client.CastleScenery.Frame;
import com.mcslop.tensuralotm.link.Cutscenes;
import com.mcslop.tensuralotm.link.Cutscenes.Play;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Plays the cutscenes. The one it is about gets a screen that draws nothing but black bars: that alone locks the controls and
 * hides what else would be drawn, while a camera that is no one's eye flies its path. The lights of a Divine Kingdom are drawn
 * in the world for everybody near, for as long as the kingdom stands.
 */
public final class CutsceneView {
    private CutsceneView() {}

    private static final ResourceLocation PUFF = TensuraLotm.id("textures/misc/fog_puff.png"), DRAIN = TensuraLotm.id("shaders/post/drain.json");
    private static final int PILLARS = 8;
    private static final float REACH = 20f, SKY = 30f;

    private static final class Show {
        final Play play;
        int age;

        Show(Play play) {
            this.play = play;
        }
    }

    private static final List<Show> KINGDOMS = new ArrayList<>();
    @Nullable
    private static Scene scene;
    /** The Door's stairs are only drawn: that high above the floor is the one on which the Lord wakes. */
    private static final float STAIRS = 1.62f;
    /** Ticks for which time has stood still here, or -1. */
    private static int still = -1;
    private static boolean drained;

    public static void start(Play play) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Show show = new Show(play);
        if (play.kind() == Cutscenes.KINGDOM) {
            KINGDOMS.removeIf(s -> s.play.entity() == play.entity());
            KINGDOMS.add(show);
        }
        if (play.kind() == Cutscenes.STILL) {
            still = 0;
            sound(SoundEvents.BELL_BLOCK, 1, 0.5);
            sound(SoundEvents.BEACON_DEACTIVATE, 1, 0.5);
            if (scene == null && mc.gameRenderer.currentEffect() == null) {
                try {
                    mc.gameRenderer.loadEffect(DRAIN);
                    drained = true;
                } catch (RuntimeException ex) {
                    TensuraLotm.LOGGER.warn("The colours stay: {}", ex.toString());
                }
            }
        }
        if (!play.self()) return;
        if (scene != null) scene.finish();
        scene = new Scene(show);
        scene.begin();
    }

    /** Whether the colours are drained just now. */
    public static boolean drains() {
        return drained || scene != null && scene.show.play.kind() == Cutscenes.LOST;
    }

    public static void clear() {
        KINGDOMS.clear();
        goOn();
        if (scene != null) scene.finish();
    }

    // ---- time ---------------------------------------------------------------------------------------------------------------
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            if (scene != null || !KINGDOMS.isEmpty() || still >= 0) clear();
            return;
        }
        if (mc.isPaused()) return;
        for (Show s : KINGDOMS) {
            s.age++;
            kingdomSounds(mc, s);
        }
        KINGDOMS.removeIf(s -> s.age > s.play.stands() + 30);
        if (scene != null) scene.advance();
        if (still >= 0) stillTick(mc);
    }

    // ---- time stands still, for everybody but the Lord ---------------------------------------------------------------------------
    private static float stillness(float t) {
        return still < 0 ? 0 : ease(t / 14f) * (1 - ease(ramp(t, Cutscenes.STILL_TICKS - 14, Cutscenes.STILL_TICKS)));
    }

    private static void stillTick(Minecraft mc) {
        if (++still >= Cutscenes.STILL_TICKS) {
            goOn();
            sound(SoundEvents.BEACON_ACTIVATE, 0.8, 0.7);
            return;
        }
        if (drained && mc.gameRenderer.currentEffect() != null) mc.gameRenderer.currentEffect().setUniform("Saturation", 1 - 0.95f * stillness(still));
        if (still % 28 == 8) sound(SoundEvents.WARDEN_HEARTBEAT, 0.8, 0.5);
    }

    private static void goOn() {
        still = -1;
        if (drained) Minecraft.getInstance().gameRenderer.shutdownEffect();
        drained = false;
    }

    /** The Fog of History over everything. */
    @SubscribeEvent
    public static void onGui(net.neoforged.neoforge.client.event.RenderGuiEvent.Pre event) {
        if (still < 0) return;
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        float t = still + mc.getTimer().getGameTimeDeltaPartialTick(true), k = stillness(t);
        int w = g.guiWidth(), h = g.guiHeight();
        g.fillGradient(0, 0, w, h / 2, (int) (k * 130) << 24 | 0x9aa0ac, (int) (k * 40) << 24 | 0x9aa0ac);
        g.fillGradient(0, h / 2, w, h, (int) (k * 40) << 24 | 0x9aa0ac, (int) (k * 190) << 24 | 0x9aa0ac);
        float say = Math.min(ramp(t, 30, 44), 1 - ramp(t, 108, 122));
        if (say > 0.05f) {
            g.pose().pushPose();
            g.pose().translate(w / 2f, h * 0.36f, 0);
            g.pose().scale(1.6f, 1.6f, 1);
            g.drawCenteredString(mc.font, Component.translatable("tensuralotm.cutscene.still"), 0, 0, (int) (say * 255) << 24 | 0xf2f4fa);
            g.pose().popPose();
        }
    }

    private static void sound(SoundEvent sound, double volume, double pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, (float) pitch, (float) volume));
    }

    private static void kingdomSounds(Minecraft mc, Show s) {
        if (mc.player == null || mc.player.position().distanceTo(s.play.at()) > 96) return;
        double near = s.play.self() ? 1 : 0.6;
        int t = s.age;
        if (t == 2 || t == 24) sound(SoundEvents.BELL_BLOCK, 0.9 * near, 0.5);
        if (t == 2) sound(SoundEvents.BELL_RESONATE, 0.8 * near, 0.5);
        if (t == 45) sound(SoundEvents.BEACON_ACTIVATE, 0.9 * near, 0.6);
        if (t >= 60 && t < 60 + 7 * PILLARS && (t - 60) % 7 == 0) {
            int i = (t - 60) / 7;
            sound(SoundEvents.AMETHYST_BLOCK_RESONATE, near, 0.6 + 0.1 * i);
            sound(SoundEvents.BEACON_POWER_SELECT, 0.35 * near, 0.5 + 0.08 * i);
        }
        if (t == 126) for (double p : new double[]{0.5, 0.63, 0.75, 1}) sound(SoundEvents.AMETHYST_BLOCK_CHIME, near, p);
        if (t == 132) {
            sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.7 * near, 0.5);
            sound(SoundEvents.WARDEN_SONIC_BOOM, 0.7 * near, 0.5);
            sound(SoundEvents.TOTEM_USE, 0.4 * near, 0.5);
        }
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static float ramp(float t, float from, float to) {
        return Mth.clamp((t - from) / (to - from), 0, 1);
    }

    // ---- the one it is about ---------------------------------------------------------------------------------------------------
    /** Black bars, and behind them a camera on its way. */
    private static final class Scene extends Screen {
        private final Show show;
        private final int length;
        @Nullable
        private Display.ItemDisplay camera;
        @Nullable
        private Screen after;
        private CameraType view;
        private boolean hidden, over;
        private int age;

        Scene(Show show) {
            super(Component.empty());
            this.show = show;
            length = switch (show.play.kind()) {
                case Cutscenes.LOST -> Cutscenes.LOST_TICKS;
                case Cutscenes.RETURN -> Cutscenes.RETURN_TICKS;
                default -> Cutscenes.KINGDOM_TICKS;
            };
        }

        void begin() {
            Minecraft mc = Minecraft.getInstance();
            view = mc.options.getCameraType();
            hidden = mc.options.hideGui;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = true;
            camera = new Display.ItemDisplay(EntityType.ITEM_DISPLAY, mc.level);
            place(0, true);
            place(0, true);
            mc.setCameraEntity(camera);
            mc.setScreen(this);
            if (show.play.kind() == Cutscenes.LOST) {
                try {
                    mc.gameRenderer.loadEffect(DRAIN);
                } catch (RuntimeException ex) {                               // a shader pack may forbid it
                    TensuraLotm.LOGGER.warn("The colours stay: {}", ex.toString());
                }
            }
        }

        void advance() {
            Minecraft mc = Minecraft.getInstance();
            if (over) return;
            age++;
            if (age >= length || mc.player == null || camera == null || camera.level() != mc.level || mc.screen != this && !(mc.screen == null)) {
                finish();
                return;
            }
            if (mc.screen == null) mc.setScreen(this);
            if (mc.getCameraEntity() != camera) mc.setCameraEntity(camera);
            place(age, false);
            if (show.play.kind() == Cutscenes.LOST) lostTick(mc);
            if (show.play.kind() == Cutscenes.RETURN) returnTick();
        }

        void finish() {
            if (over) return;
            over = true;
            if (scene == this) scene = null;
            Minecraft mc = Minecraft.getInstance();
            mc.options.setCameraType(view);
            mc.options.hideGui = hidden;
            if (mc.player != null) mc.setCameraEntity(mc.player);             // takes the drained colours with it
            if (mc.gameRenderer.currentEffect() != null && show.play.kind() == Cutscenes.LOST) mc.gameRenderer.shutdownEffect();
            if (mc.getConnection() != null) PacketDistributor.sendToServer(new Cutscenes.Seen());
            if (mc.screen == this) {
                Screen next = after;
                if (next == null && mc.player != null && mc.player.isDeadOrDying()) next = new DeathScreen(null, mc.level.getLevelData().isHardcore());
                mc.setScreen(next);
            }
        }

        // -- the camera's way --
        private void place(float t, boolean jump) {
            Vec3[] way = show.play.kind() == Cutscenes.LOST ? lostWay(t) : show.play.kind() == Cutscenes.RETURN ? returnWay(t) : kingdomWay(t);
            Vec3 eye = way[0], at = way[1];
            Minecraft mc = Minecraft.getInstance();
            var hit = mc.level.clip(new ClipContext(way.length > 2 ? way[2] : at, eye, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() != HitResult.Type.MISS) eye = hit.getLocation().lerp(way.length > 2 ? way[2] : at, 0.12);
            Vec3 d = at.subtract(eye);
            float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, pitch = (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG);
            if (show.play.kind() == Cutscenes.KINGDOM && t > 172 && mc.player != null) {     // and back behind their own eyes
                float k = ease(ramp(t, 172, 196));
                eye = eye.lerp(mc.player.getEyePosition(), k);
                yaw = Mth.rotLerp(k, yaw, mc.player.getYRot());
                pitch = Mth.lerp(k, pitch, mc.player.getXRot());
            }
            camera.xo = camera.xOld = camera.getX();
            camera.yo = camera.yOld = camera.getY();
            camera.zo = camera.zOld = camera.getZ();
            camera.yRotO = camera.getYRot();
            camera.xRotO = camera.getXRot();
            camera.setPosRaw(eye.x, eye.y, eye.z);
            camera.setYRot(jump ? yaw : camera.yRotO + Mth.wrapDegrees(yaw - camera.yRotO));
            camera.setXRot(pitch);
        }

        private static Vec3 round(Vec3 c, float degrees, double r, double up) {
            return c.add(-Mth.sin(degrees * Mth.DEG_TO_RAD) * r, up, Mth.cos(degrees * Mth.DEG_TO_RAD) * r);
        }

        /** {where it is, what it looks at}. */
        private Vec3[] lostWay(float t) {
            Play p = show.play;
            Entity risen = Minecraft.getInstance().level.getEntity(p.entity());
            Vec3 foot = risen == null ? p.at() : risen.position();
            float tall = risen == null ? 1.8f : risen.getBbHeight();
            if (t < 40) {
                float k = ease(t / 40f);
                return new Vec3[]{round(foot, p.yaw() + 12 * k, 1 + 0.3 * tall + (1.2 + 0.45 * tall) * k, 2 + 0.35 * tall + 0.2 * k), foot.add(0, 1.2 - 0.6 * k, 0)};
            }
            if (t < Cutscenes.LOST_STANDS + 2) {
                float k = ease(ramp(t, 40, Cutscenes.LOST_STANDS));
                double shake = 0.05 * k;
                Vec3 at = foot.add(0, 0.6 + 0.4 * tall * k, 0);
                return new Vec3[]{round(foot, p.yaw() + 12 + 320 * k, 2.2 + 0.75 * tall - 0.9 * Mth.sin(k * Mth.PI) + 0.3 * tall * k, 2.2 + 0.35 * tall - (1.1 + 0.3 * tall) * k)
                        .add(shake * Mth.sin(t * 2.3f), shake * Mth.sin(t * 3.1f), 0), at};
            }
            // it stands: from low down, right before it
            float k = ease(ramp(t, Cutscenes.LOST_STANDS, length)), hard = 1 - ramp(t, Cutscenes.LOST_STANDS, Cutscenes.LOST_STANDS + 30);
            float yaw = risen == null ? p.yaw() : risen.getYRot();
            return new Vec3[]{round(foot, yaw + 14, (2.2 + 1.15 * tall) * (1.1 - 0.25 * k), 0.45).add(0.16 * hard * Mth.sin(t * 2.9f), 0.16 * hard * Mth.sin(t * 3.7f), 0.16 * hard * Mth.cos(t * 2.1f)),
                    foot.add(0, tall * 0.62, 0), foot.add(0, tall * 0.5, 0)};
        }

        private Vec3[] kingdomWay(float t) {
            Play p = show.play;
            Vec3 foot = p.at(), body = foot.add(0, 1.6, 0);
            float back = p.yaw() + 180;
            if (t < 45) {
                float k = ease(t / 45f);
                return new Vec3[]{round(foot, back, 0.4 + 7.6 * k, 1.7 + 3.6 * k), body.add(round(Vec3.ZERO, p.yaw(), 3 * (1 - k), 0)), body};
            }
            if (t < 128) {
                float k = ease(ramp(t, 45, 128));
                return new Vec3[]{round(foot, back + 110 * k, 8 + 10 * k, 5.3 + 5.5 * k), body.add(0, 2.5 * k, 0), body};
            }
            float k = ease(ramp(t, 128, 160));
            return new Vec3[]{round(foot, back + 110 + 25 * k, 18 - 12 * k, 10.8 - 9.6 * k), body.add(0, 2.5 + (SKY - 8) * k, 0), body};
        }

        /** From their opening eyes, past them up to the Door, and out over the hall until all of it is seen. */
        private Vec3[] returnWay(float t) {
            Play p = show.play;
            Vec3 foot = p.at().add(0, STAIRS, 0), head = foot.add(0, 1.55, 0);
            if (t < 66) {
                float k = ease(t / 66f);
                return new Vec3[]{round(foot, p.yaw() - 8 - 10 * k, 1.15 + 1.2 * k, 1.62 - 0.1 * k), head.add(0, 0.05 + 0.15 * k, 0), head};
            }
            if (t < 124) {
                float k = ease(ramp(t, 66, 124));
                return new Vec3[]{round(foot, p.yaw() - 18 - 30 * k, 2.35 + 2.4 * k, 1.5 - 1.0 * k), head.add(0, 0.2 + 2.6 * k, 0), head};
            }
            float k = ease(ramp(t, 124, 215));
            Vec3 low = round(foot, p.yaw() - 48, 4.75, 0.5), high = foot.add(-9.5, 4.6, 9);
            return new Vec3[]{low.lerp(high, k), head.add(0, 2.8, 0).lerp(foot.add(2, 5.2, 0), k), head};
        }

        private void returnTick() {
            if (age == 8 || age == 30 || age == 52) sound(SoundEvents.WARDEN_HEARTBEAT, 1, 0.6);
            if (age == 70 || age == 80 || age == 90) sound(SoundEvents.AMETHYST_BLOCK_RESONATE, 1, 0.7 + (age - 70) * 0.02);
            if (age == 118) {
                sound(com.mcslop.tensuralotm.ModSounds.DOOR_OPEN.get(), 1, 0.8);
                sound(SoundEvents.TOTEM_USE, 0.5, 0.5);
                sound(SoundEvents.END_PORTAL_SPAWN, 0.5, 0.6);
            }
            if (age == 120 || age == 148 || age == 176) sound(SoundEvents.BELL_BLOCK, 1, 0.5);
            if (age == 150) sound(SoundEvents.BELL_RESONATE, 0.9, 0.5);
        }

        private void lostTick(Minecraft mc) {
            int stands = Cutscenes.LOST_STANDS;
            float drained = age < stands ? 1 - 0.92f * ease(age / 38f) : 0.08f + 0.92f * ease(ramp(age, stands, stands + 20));
            if (mc.gameRenderer.currentEffect() != null) mc.gameRenderer.currentEffect().setUniform("Saturation", drained);
            if (age < stands && age % (age < 40 ? 20 : age < 80 ? 13 : 8) == 1) sound(SoundEvents.WARDEN_HEARTBEAT, 1, 0.7 + age * 0.004);
            if (age == 6 || age == 34 || age == 70) sound(SoundEvents.SOUL_ESCAPE.value(), 1, 0.5);
            if (age == 18) sound(SoundEvents.WARDEN_NEARBY_CLOSEST, 0.7, 0.6);
            if (age == stands - 35) sound(com.mcslop.tensuralotm.ModSounds.TRANSFORM.get(), 1, 1);      // it is loudest as the body gives way
            if (age > 44 && age < stands - 6 && age % 11 == 0) {
                sound(SoundEvents.TURTLE_EGG_CRACK, 0.9, 0.5);
                sound(SoundEvents.SLIME_SQUISH, 0.6, 0.5);
            }
            if (age == stands) {
                sound(com.mcslop.tensuralotm.ModSounds.GROWL.get(), 1, 0.85);
                sound(SoundEvents.LIGHTNING_BOLT_IMPACT, 0.7, 0.5);
            }
            // their pathway's colour winds about the body while it twists
            if (age > 30 && age < stands) {
                int c = show.play.color();
                var dust = new DustParticleOptions(new Vector3f((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f), 1.3f);
                float k = ramp(age, 30, stands);
                for (int i = 0; i < 4; i++) {
                    float a = age * 0.34f + i * Mth.HALF_PI, r = 1.7f - 0.9f * k, y = (age * 0.06f + i * 0.5f) % 2.4f;
                    mc.level.addParticle(dust, show.play.at().x + Mth.cos(a) * r, show.play.at().y + y, show.play.at().z + Mth.sin(a) * r, 0, 0.03, 0);
                }
                if (age % 3 == 0) mc.level.addParticle(ParticleTypes.SCULK_SOUL, show.play.at().x, show.play.at().y + 0.4, show.play.at().z, 0.06 * Mth.sin(age), 0.05, 0.06 * Mth.cos(age));
            }
        }

        // -- the screen --
        @Override
        public void render(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            float t = age + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            boolean lost = show.play.kind() == Cutscenes.LOST;
            if (lost) {
                float dark = 0.35f * ease(t / 30f) * (1 - ramp(t, Cutscenes.LOST_STANDS - 2, Cutscenes.LOST_STANDS + 8));
                g.fill(0, 0, width, height, (int) (dark * 255) << 24);
                float beat = (float) Math.pow(Math.max(0, Mth.sin(t * 0.36f)), 6) * ramp(t, 10, 40) * (t < Cutscenes.LOST_STANDS ? 0.22f : 0);
                g.fillGradient(0, 0, width, height / 3, (int) (beat * 255) << 24 | 0x900808, 0x900808);
                g.fillGradient(0, height * 2 / 3, width, height, 0x900808, (int) (beat * 255) << 24 | 0x900808);
                float flash = ramp(t, Cutscenes.LOST_STANDS - 5, Cutscenes.LOST_STANDS) * (1 - ease(ramp(t, Cutscenes.LOST_STANDS + 3, Cutscenes.LOST_STANDS + 22)));
                if (flash > 0.01f) g.fill(0, 0, width, height, (int) (flash * 255) << 24 | 0xffffff);
                float out = ease(ramp(t, length - 12, length));
                if (out > 0.01f) g.fill(0, 0, width, height, (int) (out * 255) << 24);
            }
            if (show.play.kind() == Cutscenes.RETURN) {
                // lids that open, close once more, and open
                float lids = 1 - ease(ramp(t, 12, 34)) + ease(ramp(t, 40, 46)) - ease(ramp(t, 46, 56));
                int lid = (int) (height * 0.52f * Mth.clamp(lids, 0, 1));
                g.fill(0, 0, width, lid, 0xff000000);
                g.fill(0, height - lid, width, height, 0xff000000);
                float flash = ramp(t, 114, 118) * (1 - ease(ramp(t, 119, 140)));
                if (flash > 0.01f) g.fill(0, 0, width, height, (int) (flash * 235) << 24 | 0xe8f0ff);
                float out = ease(ramp(t, length - 16, length));
                if (out > 0.01f) g.fill(0, 0, width, height, (int) (out * 255) << 24 | 0xc8ccd6);
            }
            int bar = (int) (height * 0.115f * ease(Math.min(t / 16f, (length - t) / 10f)));
            g.fill(0, 0, width, bar, 0xff000000);
            g.fill(0, height - bar, width, height, 0xff000000);
            if (bar > 14) {
                g.drawString(font, Component.translatable("tensuralotm.cutscene.skip"), width - 8 - font.width(Component.translatable("tensuralotm.cutscene.skip")), height - bar / 2 - 4, 0xff6c6c74, false);
            }
            boolean back = show.play.kind() == Cutscenes.RETURN;
            float say = lost ? Math.min(ramp(t, Cutscenes.LOST_STANDS + 16, Cutscenes.LOST_STANDS + 26), 1 - ramp(t, length - 14, length - 6))
                    : back ? Math.min(ramp(t, 172, 186), 1 - ramp(t, 246, 256)) : Math.min(ramp(t, 138, 150), 1 - ramp(t, 172, 184));
            if (say > 0.05f) {
                Component text = Component.translatable(lost ? "tensuralotm.cutscene.lost" : back ? "tensuralotm.cutscene.return" : "tensuralotm.cutscene.kingdom");
                g.pose().pushPose();
                g.pose().translate(width / 2f, height - bar - 30, 0);
                g.pose().scale(1.6f, 1.6f, 1);
                g.drawCenteredString(font, text, 0, 0, (int) (say * 255) << 24 | (lost ? 0xe04848 : back ? 0xe6ecff : 0xfff0c8));
                g.pose().popPose();
            }
        }

        @Override
        public void renderBackground(@NotNull GuiGraphics g, int mouseX, int mouseY, float partialTick) {}

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public boolean keyPressed(int key, int scan, int modifiers) {
            if (age > 10 && (key == 256 || key == 32 || key == 257)) finish();        // escape, space, enter
            return true;
        }

        @Override
        public void onClose() {
            finish();
        }
    }

    /** "You died" waits until it is over. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreen(ScreenEvent.Opening event) {
        Scene s = scene;
        if (s == null || s.over || event.getNewScreen() == s) return;
        if (event.getNewScreen() instanceof DeathScreen) s.after = event.getNewScreen();
        if (event.getNewScreen() == null || event.getNewScreen() instanceof DeathScreen) event.setCanceled(true);
    }

    /** The one who fell is what gets up: there are not two of them. */
    @SubscribeEvent
    public static void onPlayer(RenderPlayerEvent.Pre event) {
        Scene s = scene;
        if (s == null || event.getEntity() != Minecraft.getInstance().player) return;
        if (s.show.play.kind() == Cutscenes.RETURN) {                         // the camera never enters their head
            if (event.getEntity() == Minecraft.getInstance().player) event.getPoseStack().translate(0, STAIRS, 0);
            return;
        }
        if (s.show.play.kind() == Cutscenes.LOST || s.age < 4 || s.age > 190) event.setCanceled(true);
    }

    // ---- the kingdom, for everybody -------------------------------------------------------------------------------------------
    private static float dark(Show s, float partial) {
        float t = s.age + partial, end = s.play.stands();
        float away = (float) Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(s.play.at());
        float lasting = Mth.lerp(ease(ramp(t, 170, 220)), 0.86f, 0.45f);
        return ease(t / 40f) * lasting * (1 - ease(ramp(t, end - 10, end + 20))) * (1 - ramp(away, 60, 110));
    }

    private static float darkest(float partial) {
        float d = 0;
        for (Show s : KINGDOMS) d = Math.max(d, dark(s, partial));
        return d;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (KINGDOMS.isEmpty()) return;
        float d = darkest((float) event.getPartialTick());
        event.setRed(Mth.lerp(d, event.getRed(), 0.03f));
        event.setGreen(Mth.lerp(d, event.getGreen(), 0.02f));
        event.setBlue(Mth.lerp(d, event.getBlue(), 0.07f));
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        Scene s0 = scene;
        if (s0 != null && s0.show.play.kind() == Cutscenes.RETURN && event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) returning(event, s0);
        if (KINGDOMS.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) night(darkest(partial));
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Frame f = CastleScenery.frame(event);
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        for (Show s : KINGDOMS) kingdom(f, s, s.age + partial);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /** The signs of the Fool, the Error and the Door sink into them; then the Door's light, and the fog that goes out over the world. */
    private static void returning(RenderLevelStageEvent event, Scene s) {
        Frame f = CastleScenery.frame(event);
        float t = s.age + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        Vec3 at = s.show.play.at();
        float x = (float) at.x, y = (float) at.y + STAIRS, z = (float) at.z, gateX = x + 5, heart = (float) at.y + 13;
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        float in = ramp(t, 62, 116), open = ease(ramp(t, 116, 150)), left = 1 - ramp(t, 250, 270);
        if (in > 0 && in < 1) {
            RenderSystem.defaultBlendFunc();
            CastleScenery.fogShader();
            String[] signs = {"fool", "error", "door"};
            for (int i = 0; i < 3; i++) {
                ResourceLocation icon = ResourceLocation.fromNamespaceAndPath("lotmcraft", "textures/gui/icons/" + signs[i] + "_icon.png");
                if (Minecraft.getInstance().getResourceManager().getResource(icon).isEmpty()) continue;
                float k = ease(in), a = i * Mth.TWO_PI / 3 + t * 0.05f + 5 * k * k, r = 2.3f * (1 - k), size = 0.95f - 0.6f * k * k;
                CastleGate.picture(icon);
                BufferBuilder b = CastleScenery.begin();
                CastleScenery.sprite(b, f, x + Mth.cos(a) * r, y + 1.3 + 0.5 * Mth.sin(t * 0.07f + i) * (1 - k), z + Mth.sin(a) * r, size, size, 0, 1, 1, 1, ramp(t, 62, 74) * (1 - ramp(in, 0.9f, 1)));
                CastleScenery.end(b);
            }
        }
        CastleScenery.fogShader();
        RenderSystem.setShaderTexture(0, PUFF);
        if (open > 0) {                                                        // the fog goes out from the Door, along the hall
            RenderSystem.defaultBlendFunc();
            BufferBuilder b = CastleScenery.begin();
            for (int i = 0; i < 90; i++) {
                float life = Mth.clamp((t - 118 - 50 * CastleScenery.hash(i, 91)) / 70f, 0, 1), side = CastleScenery.hash(i, 92) * 2 - 1;
                if (life <= 0 || life >= 1) continue;
                float px = gateX - 44 * life, pz = z + side * (4 + 9 * life), py = y + 1.2f + 5 * CastleScenery.hash(i, 93) * (1 - 0.5f * life), size = 3 + 9 * life;
                float near = Mth.clamp((f.distance(px, py, pz) - size * 0.5f) / 5f, 0, 1);
                CastleScenery.sprite(b, f, px, py, pz, size, size * 0.6f, i, 0.72f, 0.75f, 0.82f, 0.5f * Mth.sin(life * Mth.PI) * near);
            }
            CastleScenery.end(b);
        }
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        BufferBuilder b = CastleScenery.begin();
        float glow = ease(in) * (1 - ramp(t, 124, 170));
        CastleScenery.sprite(b, f, x, y + 1.2, z, 3.2f * glow, 3.8f * glow, 0, 0.55f, 0.62f, 1f, 0.35f * glow);
        if (glow > 0) {
            for (int i = 0; i < 24; i++) {                                     // what they held on to comes home
                float life = Mth.frac(t * 0.02f + i / 24f), a = i * 2.4f + t * 0.03f, r = 3.4f * (1 - life);
                CastleScenery.sprite(b, f, x + Mth.cos(a) * r, y + 0.3 + 2.4 * CastleScenery.hash(i, 94), z + Mth.sin(a) * r, 0.16f, 0.16f, 0, 1f, 0.82f, 0.5f, Mth.sin(life * Mth.PI) * glow);
            }
        }
        if (open > 0) {
            for (int i = 0; i < 18; i++) {                                     // rays, from the Door's heart past the one before it
                float a = -1.25f + 2.5f * (i + 0.5f) / 18, up = CastleScenery.hash(i, 95) * 1.1f - 0.55f, waver = 0.6f + 0.4f * Mth.sin(t * 0.05f + i * 2.3f), far = 34 * open;
                CastleScenery.line(b, f, gateX - 1, heart - 4, z, gateX - 1 - Mth.cos(a) * far, heart - 4 + up * far, z + Mth.sin(a) * far, 1.5f, 0.6f, 0.72f, 1f, 0.16f * waver * open * left);
            }
            CastleScenery.sprite(b, f, gateX - 1.5, heart - 2, z, 26 * open, 30 * open, 0, 0.66f, 0.76f, 1f, 0.34f * open * left);
            for (int i = 0; i < 4; i++) {
                float k = ramp(t, 118 + 26 * i, 172 + 26 * i);
                if (k > 0 && k < 1) ring(b, f, x, y + 0.25f + 0.1f * i, z, 40 * ease(k), 0.9f, 0.72f, 0.8f, 1f, 0.8f * (1 - k), 0);
            }
        }
        CastleScenery.end(b);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /** Night over the sky alone, not the land. */
    private static void night(float d) {
        sky(0.02f, 0.015f, 0.06f, d);
    }

    static void sky(float red, float green, float blue, float d) {
        if (d < 0.01f) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        CastleScenery.fogShader();
        RenderSystem.setShaderTexture(0, PUFF);
        BufferBuilder b = CastleScenery.begin();
        float r = 60;
        float[][] c = {{-r, -r, -r}, {r, -r, -r}, {r, r, -r}, {-r, r, -r}, {-r, -r, r}, {r, -r, r}, {r, r, r}, {-r, r, r}};
        for (int[] face : new int[][]{{0, 1, 2, 3}, {4, 5, 6, 7}, {0, 4, 7, 3}, {1, 5, 6, 2}, {3, 2, 6, 7}, {0, 1, 5, 4}}) {
            for (int i : face) b.addVertex(c[i][0], c[i][1], c[i][2]).setUv(0.5f, 0.5f).setColor(red, green, blue, d);
        }
        CastleScenery.end(b);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void kingdom(Frame f, Show s, float t) {
        Play p = s.play;
        float red = (p.color() >> 16 & 255) / 255f, green = (p.color() >> 8 & 255) / 255f, blue = (p.color() & 255) / 255f;
        float paleR = 0.5f + red / 2, paleG = 0.5f + green / 2, paleB = 0.5f + blue / 2;
        float left = 1 - ease(ramp(t, p.stands() - 10, p.stands() + 25));
        float x = (float) p.at().x, y = (float) p.at().y + 0.12f, z = (float) p.at().z;
        float spread = ease(ramp(t, 45, 95)), opened = ease(ramp(t, 128, 158)), calm = Mth.lerp(ramp(t, 190, 240), 1f, 0.55f) * left;
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        CastleScenery.fogShader();
        RenderSystem.setShaderTexture(0, PUFF);
        BufferBuilder b = CastleScenery.begin();
        if (spread > 0) {                                                      // the ring, and a fainter one that follows it
            ring(b, f, x, y, z, REACH * spread, 0.9f, red, green, blue, 0.9f * calm, t * 0.01f);
            ring(b, f, x, y, z, REACH * spread, 0.3f, 1, 1, 1, 0.9f * calm, t * 0.01f);
            ring(b, f, x, y, z, REACH * spread * 0.62f, 0.4f, paleR, paleG, paleB, 0.5f * calm, -t * 0.01f);
            flat(b, f, x, y - 0.04f, z, REACH * 2.3f * spread, 0, red, green, blue, 0.26f * calm);
        }
        for (int i = 0; i < PILLARS; i++) {
            float up = ease(ramp(t, 60 + 7 * i, 84 + 7 * i));
            if (up <= 0) continue;
            float a = i * Mth.TWO_PI / PILLARS + 0.39f, px = x + Mth.cos(a) * REACH, pz = z + Mth.sin(a) * REACH, high = 17f * up;
            float breathe = calm * (0.85f + 0.15f * Mth.sin(t * 0.09f + i));
            CastleScenery.line(b, f, px, y - 1, pz, px, y + high, pz, 2.6f, red, green, blue, 0.50f * breathe);
            CastleScenery.line(b, f, px, y - 1, pz, px, y + high, pz, 1.1f, paleR, paleG, paleB, 0.85f * breathe);
            CastleScenery.line(b, f, px, y - 1, pz, px, y + high, pz, 0.35f, 1, 1, 1, breathe);
            CastleScenery.sprite(b, f, px, y + high, pz, 4.2f, 4.2f, 0, paleR, paleG, paleB, 0.8f * breathe);
            flat(b, f, px, y, pz, 6f, 0, red, green, blue, 0.6f * breathe);
            if (opened > 0) CastleScenery.line(b, f, px, y + high, pz, Mth.lerp(opened, px, x), Mth.lerp(opened, y + high, y + SKY), Mth.lerp(opened, pz, z), 0.35f, paleR, paleG, paleB, 0.55f * breathe);
        }
        if (opened > 0) {
            CastleScenery.line(b, f, x, y - 1, z, x, y + SKY, z, 5f, red, green, blue, 0.22f * opened * calm);       // its light on the one below
            CastleScenery.line(b, f, x, y - 1, z, x, y + SKY, z, 1.6f, paleR, paleG, paleB, 0.25f * opened * calm);
            CastleScenery.sprite(b, f, x, y + SKY, z, 44 * opened, 34 * opened, 0, red, green, blue, 0.42f * calm);
            float burst = ramp(t, 130, 150);
            if (burst < 1) {
                CastleScenery.sprite(b, f, x, y + SKY, z, 90 * burst, 60 * burst, 0, 1, 1, 1, 0.8f * (1 - burst));
                ring(b, f, x, y + SKY - 0.5f, z, 44 * burst, 2.5f, paleR, paleG, paleB, 1 - burst, 0);
            }
        }
        CastleScenery.end(b);
        if (!p.pathway().matches("[a-z_]+")) return;
        ResourceLocation icon = ResourceLocation.fromNamespaceAndPath("lotmcraft", "textures/gui/icons/" + p.pathway() + "_icon.png");
        if (Minecraft.getInstance().getResourceManager().getResource(icon).isEmpty()) return;
        RenderSystem.defaultBlendFunc();
        CastleGate.picture(icon);
        b = CastleScenery.begin();
        if (spread > 0.1f) flat(b, f, x, y + 0.03f, z, 13f * spread, t * 0.006f, 1, 1, 1, 0.75f * calm);
        if (opened > 0) flat(b, f, x, y + SKY, z, 27f * opened, -t * 0.004f + 2.4f * (1 - opened), 1, 1, 1, Math.min(1, opened * 1.3f) * left);
        CastleScenery.end(b);
    }

    private static void ring(BufferBuilder b, Frame f, float x, float y, float z, float r, float width, float red, float green, float blue, float alpha, float turn) {
        int n = 56;
        for (int i = 0; i < n; i++) {
            float a = turn + i * Mth.TWO_PI / n, c = turn + (i + 1) * Mth.TWO_PI / n;
            CastleScenery.line(b, f, x + Mth.cos(a) * r, y, z + Mth.sin(a) * r, x + Mth.cos(c) * r, y, z + Mth.sin(c) * r, width, red, green, blue, alpha);
        }
    }

    /** A picture lying flat, turned by {@code turn}. */
    private static void flat(BufferBuilder b, Frame f, float x, float y, float z, float size, float turn, float red, float green, float blue, float alpha) {
        float cos = Mth.cos(turn) * size / 2, sin = Mth.sin(turn) * size / 2;
        float[][] c = {{-1, -1, 0, 0}, {1, -1, 1, 0}, {1, 1, 1, 1}, {-1, 1, 0, 1}};
        for (float[] v : c) {
            b.addVertex((float) (x + v[0] * cos - v[1] * sin - f.x()), (float) (y - f.y()), (float) (z + v[0] * sin + v[1] * cos - f.z())).setUv(v[2], v[3])
                    .setColor(Mth.clamp(red, 0, 1), Mth.clamp(green, 0, 1), Mth.clamp(blue, 0, 1), Mth.clamp(alpha, 0, 1));
        }
    }
}
