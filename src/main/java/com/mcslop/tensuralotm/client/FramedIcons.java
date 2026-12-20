package com.mcslop.tensuralotm.client;

import com.mcslop.tensuralotm.TensuraLotm;
import com.mcslop.tensuralotm.skill.SkillIcons;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.jetbrains.annotations.NotNull;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Paints a frame and a ground of the pathway's colour round a LOTMCraft ability picture, once for each picture and session. */
public final class FramedIcons implements ResourceManagerReloadListener {
    private static final int SIZE = 64, INSIDE = 46;
    private static final Map<ResourceLocation, ResourceLocation> DONE = new HashMap<>();
    private static final Map<String, NativeImage> FRAMES = new HashMap<>();

    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new FramedIcons());
        SkillIcons.painter = FramedIcons::paint;
    }

    @Override
    public void onResourceManagerReload(@NotNull ResourceManager manager) {
        var textures = Minecraft.getInstance().getTextureManager();
        DONE.forEach((plain, made) -> { if (!made.equals(plain)) textures.release(made); });
        DONE.clear();
        FRAMES.values().forEach(NativeImage::close);
        FRAMES.clear();
    }

    private static ResourceLocation paint(ResourceLocation plain, String frame, int color) {
        if (!RenderSystem.isOnRenderThread()) return plain;
        ResourceLocation done = DONE.get(plain);
        if (done == null) {
            done = make(plain, frame, color);
            DONE.put(plain, done);
        }
        return done;
    }

    private static NativeImage read(ResourceLocation id) throws java.io.IOException {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(id)) {
            return NativeImage.read(in);
        }
    }

    /** Any trouble and the picture stays as it is. */
    private static ResourceLocation make(ResourceLocation plain, String frame, int color) {
        try (NativeImage sign = read(plain)) {
            NativeImage border = FRAMES.get(frame);
            if (border == null) FRAMES.put(frame, border = read(TensuraLotm.id("textures/skill/frame_" + frame + ".png")));
            int side = Math.min(sign.getWidth(), sign.getHeight());              // an animated picture: its first frame
            float red = (color >> 16 & 255) / 255f, green = (color >> 8 & 255) / 255f, blue = (color & 255) / 255f;
            float strongest = Math.max(0.35f, Math.max(red, Math.max(green, blue)));
            red /= strongest;
            green /= strongest;
            blue /= strongest;
            float[][] lit = new float[SIZE * SIZE][];
            int from = (SIZE - INSIDE) / 2;
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
                int sx = x - from, sy = y - from;
                lit[y * SIZE + x] = sx < 0 || sy < 0 || sx >= INSIDE || sy >= INSIDE ? new float[4] : sample(sign, side, sx, sy);
            }
            NativeImage out = new NativeImage(SIZE, SIZE, false);
            for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
                float dx = x - 31.5f, dy = y - 31.5f, far = Mth.clamp((float) Math.sqrt(dx * dx + dy * dy) / 38f, 0, 1);
                float ray = 0.5f + 0.5f * Mth.cos((float) Math.atan2(dy, dx) * 12), light = (float) Math.pow(1 - far, 1.2) + 0.14f * ray * far * (1 - far) * 4;
                float[] c = new float[3], own = {red, green, blue};
                for (int i = 0; i < 3; i++) c[i] = own[i] * 0.20f + light * (own[i] * 0.62f + 0.20f);
                float shadow = 0;                                                 // a dark edge lifts the sign off its ground
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {2, 2}, {0, 2}}) {
                    int sx = x - d[0], sy = y - d[1];
                    if (sx >= 0 && sy >= 0 && sx < SIZE && sy < SIZE) shadow = Math.max(shadow, lit[sy * SIZE + sx][3]);
                }
                float[] s = lit[y * SIZE + x];
                int edge = border.getPixelRGBA(x * border.getWidth() / SIZE, y * border.getHeight() / SIZE);
                float ea = (edge >>> 24) / 255f;
                int argb = 255;
                for (int i = 2; i >= 0; i--) {
                    float v = c[i] * (1 - 0.72f * shadow);
                    v = v * (1 - s[3]) + s[i] * s[3];
                    v = v * (1 - ea) + (edge >> 8 * i & 255) / 255f * ea;
                    argb = argb << 8 | Mth.clamp(Math.round(v * 255), 0, 255);
                }
                out.setPixelRGBA(x, y, argb);                                     // NativeImage keeps red lowest
            }
            ResourceLocation made = TensuraLotm.id("framed/" + plain.getNamespace() + "/" + plain.getPath());
            Minecraft.getInstance().getTextureManager().register(made, new DynamicTexture(out));
            return made;
        } catch (java.io.IOException | RuntimeException ex) {
            TensuraLotm.LOGGER.debug("No frame for {}: {}", plain, ex.toString());
            return plain;
        }
    }

    /** One pixel of the picture fitted into the frame: the mean of what it covers, or a hard pixel where the picture is small. */
    private static float[] sample(NativeImage sign, int side, int x, int y) {
        int x0 = x * side / INSIDE, y0 = y * side / INSIDE, x1 = Math.max(x0 + 1, (x + 1) * side / INSIDE), y1 = Math.max(y0 + 1, (y + 1) * side / INSIDE);
        float r = 0, g = 0, b = 0, a = 0;
        for (int j = y0; j < y1; j++) for (int i = x0; i < x1; i++) {
            int p = sign.getPixelRGBA(i, j);
            float pa = (p >>> 24) / 255f;
            r += (p & 255) / 255f * pa;
            g += (p >> 8 & 255) / 255f * pa;
            b += (p >> 16 & 255) / 255f * pa;
            a += pa;
        }
        return a <= 0 ? new float[4] : new float[]{r / a, g / a, b / a, a / ((x1 - x0) * (y1 - y0))};
    }
}
