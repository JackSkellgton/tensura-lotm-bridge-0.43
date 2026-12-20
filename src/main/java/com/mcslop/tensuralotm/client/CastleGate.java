package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.ModSounds;
import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.client.CastleScenery.Frame;
import com.mcslop.tensuralotm.link.CastleFogSync;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * What stands at the head of the Sefirah Castle's hall, after the tarot card of The Fool: the Door of Light, a black carved
 * gate thirty blocks high, its opening full of pale limbs that coil in white light and pour out over a cracked stair, with
 * dark ones about its pillars. One step of the stair shines for every Sequence its master has climbed. It rises out of the
 * floor when they arrive, and opens with a burst of light. Behind the master's chair hangs the sign of the Lord of Mysteries;
 * over every other chair the symbol of whoever sits there (nothing for one without a pathway).
 * The two meshes were modelled for this in Blender; GateModel draws them.
 */
final class CastleGate {
    private CastleGate() {}

    private static final ResourceLocation PUFF = TensuraLotm.id("textures/misc/fog_puff.png");

    /** The gate's front, its middle, its threshold. The mesh is measured from there: its opening is 11 blocks wide and 22 high. */
    private static final float X = 35.6f, Z = 0.5f, BASE = -57.0f;
    /** The sign's place behind the master's chair: the lowest point of its silver stands just under the top of the back. */
    private static final float SIGN_X = 26.6f, SIGN_Y = -52.4f, HEART = 3.45f;
    private static final GateModel DOOR = new GateModel("door"), SIGN = new GateModel("sign");

    // ---- pictures that must not shimmer when they are small on the screen -------------------------------------------------
    private static final Set<AbstractTexture> SMOOTH = Collections.newSetFromMap(new WeakHashMap<>());

    static void picture(ResourceLocation id) {
        AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(id);
        if (SMOOTH.add(texture)) {
            texture.bind();
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 5);
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD, 5);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            texture.setFilter(true, true);
        }
        RenderSystem.setShaderTexture(0, id);
    }

    // ---- its coming, and its voice --------------------------------------------------------------------------------------------
    private static SoundInstance hum;

    /** @param before how far it had come a tick ago, 0 to 1 */
    static void tick(float before, float now) {
        if (before <= 0 && now > 0) play(ModSounds.DOOR_RISE.get(), 1f, 1f);
        if (before < 0.51f && now >= 0.51f) play(ModSounds.DOOR_OPEN.get(), 1f, 1f);      // its burst comes 18 ticks in, with the light
        if (now < 0.8f) return;
        var sounds = Minecraft.getInstance().getSoundManager();
        long time = Minecraft.getInstance().level.getGameTime();
        if (hum == null || time % 40 == 0 && !sounds.isActive(hum)) {
            hum = new SimpleSoundInstance(ModSounds.DOOR_HUM.get().getLocation(), SoundSource.AMBIENT, 0.8f, 1f, RandomSource.create(), true, 0,
                    SoundInstance.Attenuation.LINEAR, X - 1, BASE + 6, Z, false);
            sounds.play(hum);
        }
        if (time % 97 == 0) play(ModSounds.DOOR_COIL.get(), 0.75f, 0.75f + 0.4f * CastleScenery.hash((int) (time / 97), 5));
    }

    static void leave() {
        if (hum != null) Minecraft.getInstance().getSoundManager().stop(hum);
        hum = null;
    }

    private static void play(SoundEvent sound, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound.getLocation(), SoundSource.AMBIENT, volume, pitch,
                RandomSource.create(), false, 0, SoundInstance.Attenuation.LINEAR, X - 1, BASE + 6, Z, false));
    }

    // ---- what hides it, and what does not ---------------------------------------------------------------------------------------
    /**
     * The hall's walls and vault are tinted glass, which would lie over the gate like a dirty pane and cut it in two. So the
     * depth of the solid things is kept from before the glass is drawn, and given back before the gate is.
     */
    private static com.mojang.blaze3d.pipeline.TextureTarget solid;

    static void early() {
        var main = Minecraft.getInstance().getMainRenderTarget();
        if (solid != null && (solid.width != main.width || solid.height != main.height || solid.isStencilEnabled() != main.isStencilEnabled())) {
            solid.destroyBuffers();
            solid = null;
        }
        if (solid == null) {
            solid = new com.mojang.blaze3d.pipeline.TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            if (main.isStencilEnabled()) solid.enableStencil();
        }
        solid.copyDepthFrom(main);
        main.bindWrite(false);
    }

    /**
     * @param sequence the master's Sequence (10 without one), or -1 for a guest, who sees only the signs
     * @param awake    whether the Door may be opened right now
     */
    static void late(Frame f, float shown, int sequence, boolean awake) {
        if (solid != null) {
            var main = Minecraft.getInstance().getMainRenderTarget();
            main.copyDepthFrom(solid);
            main.bindWrite(false);
        }
        boolean master = sequence >= 0;
        float open = Mth.clamp((shown - 0.40f) / 0.45f, 0f, 1f), pulse = 0.85f + 0.15f * Mth.sin(f.time() * 0.8f);
        RenderSystem.setShaderTexture(0, PUFF);
        RenderSystem.defaultBlendFunc();
        BufferBuilder b;
        if (master) {
            // the dark it stands in, so that its light is seen
            b = CastleScenery.begin();
            float night = Mth.clamp(shown * 2.2f, 0f, 1f);
            wall(b, f, X + 6.5f, BASE + 11, Z, 74, 62, 0.035f, 0.042f, 0.065f, 0.88f * night);
            wall(b, f, X + 6f, BASE + 9, Z, 46, 48, 0.030f, 0.036f, 0.058f, 0.85f * night);
            CastleScenery.end(b);
            solidly(() -> DOOR.draw(f, X, BASE, Z, shown, Mth.clamp(10 - sequence, 0, 10), awake));
        }
        float bob = 0.05f * Mth.sin(f.time() * 0.6f), y = SIGN_Y + bob;
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        CastleScenery.fogShader();
        RenderSystem.setShaderTexture(0, PUFF);
        b = CastleScenery.begin();
        wall(b, f, SIGN_X + 0.45f, y + 3.2f, Z, 11f, 11f, 0.03f, 0.036f, 0.055f, 0.90f * shown);
        for (int i = 0; i < 3; i++) wall(b, f, SIGN_X + 0.40f - 0.03f * i, y + 3.3f, Z, 9.5f - i, 10f - i, 0.03f, 0.036f, 0.055f, 0.80f * shown);
        CastleScenery.end(b);
        solidly(() -> SIGN.draw(f, SIGN_X, y, Z, shown, 0, false));
        for (CastleFogSync.Seat seat : CastleFogSync.clientSeats) symbol(f, seat, shown);

        CastleScenery.fogShader();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.setShaderTexture(0, PUFF);
        b = CastleScenery.begin();
        float heart = y + HEART, glint = (0.55f + 0.45f * (float) Math.pow(Mth.sin(f.time() * 0.55f), 8)) * shown;
        CastleScenery.sprite(b, f, SIGN_X - 0.3, heart, Z, 2.2f, 2.2f, 0, 1f, 0.80f, 0.42f, 0.40f * glint);
        CastleScenery.sprite(b, f, SIGN_X - 0.3, heart, Z, 6.4f * glint, 0.13f, 0, 1f, 0.86f, 0.55f, 0.9f * glint);
        CastleScenery.sprite(b, f, SIGN_X - 0.3, heart, Z, 0.13f, 6.8f * glint, 0, 1f, 0.88f, 0.6f, 0.9f * glint);
        if (master) light(b, f, shown, open, pulse * (awake ? 1.3f : 1f));
        CastleScenery.end(b);
        RenderSystem.defaultBlendFunc();
    }

    private static void solidly(Runnable draw) {
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        draw.run();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
    }

    /** What the opening sheds: a haze before it, beams that fan out over the stair, and dust and shards that drift in them. */
    private static void light(BufferBuilder b, Frame f, float shown, float open, float pulse) {
        float burst = (float) Math.exp(-Math.pow((shown - 0.66) / 0.07, 2));
        wall(b, f, X - 1.6f, BASE + 10, Z, 19, 27, 0.70f, 0.78f, 0.90f, 0.26f * open * pulse + 0.6f * burst);
        wall(b, f, X - 3.4f, BASE + 4, Z, 16, 13, 0.70f, 0.80f, 0.95f, 0.16f * open * pulse + 0.4f * burst);
        if (burst > 0.01f) CastleScenery.sprite(b, f, X - 2, BASE + 9, Z, 60 * burst, 46 * burst, 0, 0.8f, 0.9f, 1f, 0.7f * burst);
        for (int i = 0; i < 13; i++) {
            float at = (i + 0.5f) / 13 * 2 - 1, r = CastleScenery.hash(i, 81), waver = 0.5f + 0.5f * Mth.sin(f.time() * (0.35f + 0.4f * r) + i * 2.1f);
            float high = BASE + 5 + 14 * CastleScenery.hash(i, 82), sway = 0.8f * Mth.sin(f.time() * 0.17f + i);
            beam(b, f, X - 0.9f, high, Z + at * 4.6f, X - 12.5f - 3 * r, high + 1.5f - 11 * r, Z + at * 12 + sway, 1.0f + 1.5f * r, 0.15f * waver * open * pulse);
        }
        for (int i = 0; i < 70; i++) {
            float life = Mth.frac(f.time() * (0.035f + 0.05f * CastleScenery.hash(i, 84)) + CastleScenery.hash(i, 85)), side = CastleScenery.hash(i, 86) * 2 - 1;
            float size = 0.07f + 0.13f * CastleScenery.hash(i, 87), out = 1.2f + 9 * life;
            CastleScenery.sprite(b, f, X - out, BASE + 1 + 17 * CastleScenery.hash(i, 88) + 1.4f * Mth.sin(life * 5 + i) - 2 * life, Z + side * (4.5f + 4.5f * life), size, size, 0,
                    0.82f, 0.91f, 1f, 0.85f * Mth.sin(life * Mth.PI) * open);
        }
    }

    /** The sign of a guest's pathway, over the back of their chair. */
    private static void symbol(Frame f, CastleFogSync.Seat seat, float shown) {
        if (seat.index() < 0 || seat.index() >= 20 || !seat.pathway().matches("[a-z_]+")) return;
        ResourceLocation icon = ResourceLocation.fromNamespaceAndPath("lotmcraft", "textures/gui/icons/" + seat.pathway() + "_icon.png");
        if (Minecraft.getInstance().getResourceManager().getResource(icon).isEmpty()) return;
        boolean north = seat.index() < 10;
        float x = -17.5f + 4f * (seat.index() % 10), z = north ? -6.5f : 7.5f, size = 1.15f, glow = 0.88f + 0.12f * Mth.sin(f.time() * 0.9f + seat.index());
        float y = -53.8f + 0.05f * Mth.sin(f.time() * 0.7f + seat.index() * 1.3f);
        picture(icon);
        BufferBuilder b = CastleScenery.begin();
        // seen right from the hall, whichever side it hangs on
        float way = north ? -1 : 1;
        vertex(b, f, x - size * way, y - size, z, 1, 1, glow, glow, glow, shown);
        vertex(b, f, x + size * way, y - size, z, 0, 1, glow, glow, glow, shown);
        vertex(b, f, x + size * way, y + size, z, 0, 0, glow, glow, glow, shown);
        vertex(b, f, x - size * way, y + size, z, 1, 0, glow, glow, glow, shown);
        CastleScenery.end(b);
    }

    // ---- shapes ---------------------------------------------------------------------------------------------------------------
    /** An upright picture across the hall, seen right by whoever looks up it. */
    private static void wall(BufferBuilder b, Frame f, float x, float y, float z, float w, float h, float red, float green, float blue, float alpha) {
        vertex(b, f, x, y - h / 2, z - w / 2, 0, 1, red, green, blue, alpha);
        vertex(b, f, x, y - h / 2, z + w / 2, 1, 1, red, green, blue, alpha);
        vertex(b, f, x, y + h / 2, z + w / 2, 1, 0, red, green, blue, alpha);
        vertex(b, f, x, y + h / 2, z - w / 2, 0, 0, red, green, blue, alpha);
    }

    /** A beam of light, soft across, that fades to nothing at its far end. */
    private static void beam(BufferBuilder b, Frame f, float x0, float y0, float z0, float x1, float y1, float z1, float width, float alpha) {
        var along = new org.joml.Vector3f(x1 - x0, y1 - y0, z1 - z0);
        var side = new org.joml.Vector3f((float) (x0 - f.x()), (float) (y0 - f.y()), (float) (z0 - f.z())).cross(along);
        if (side.lengthSquared() < 1e-6f) return;
        side.normalize(width / 2);
        alpha *= Mth.clamp((Math.min(f.distance(x0, y0, z0), Math.min(f.distance(x1, y1, z1), f.distance((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2))) - 1.5f) / 4f, 0f, 1f);
        vertex(b, f, x0 - side.x, y0 - side.y, z0 - side.z, 0f, 0.5f, 0.66f, 0.78f, 0.98f, alpha);
        vertex(b, f, x1 - side.x * 2.4f, y1 - side.y * 2.4f, z1 - side.z * 2.4f, 0f, 0.5f, 0.66f, 0.78f, 0.98f, 0);
        vertex(b, f, x1 + side.x * 2.4f, y1 + side.y * 2.4f, z1 + side.z * 2.4f, 1f, 0.5f, 0.66f, 0.78f, 0.98f, 0);
        vertex(b, f, x0 + side.x, y0 + side.y, z0 + side.z, 1f, 0.5f, 0.66f, 0.78f, 0.98f, alpha);
    }

    private static void vertex(BufferBuilder b, Frame f, float x, float y, float z, float u, float v, float red, float green, float blue, float alpha) {
        b.addVertex((float) (x - f.x()), (float) (y - f.y()), (float) (z - f.z())).setUv(u, v)
                .setColor(Mth.clamp(red, 0f, 1f), Mth.clamp(green, 0f, 1f), Mth.clamp(blue, 0f, 1f), Mth.clamp(alpha, 0f, 1f));
    }
}
