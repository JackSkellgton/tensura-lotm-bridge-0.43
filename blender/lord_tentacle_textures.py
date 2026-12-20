"""Draws the three textures of client/LordTentacles.java (own art, computed here; no Blender needed):
  lord_tentacle.png        skin 96x256 (u = 0/1 is the back, u = 0.5 the underside, v root -> tip) + sucker in a 32 px strip
  lord_tentacle_gloss.png  the wet shine, looked up by the normal as the viewer sees it (64x64)
  lord_tentacle_runes.png  only the engraved swirls, as light (96x256)
Run: python blender/lord_tentacle_textures.py   (from the project folder)
"""
import math
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/main/resources/assets/tensuralotm/textures/entity')
W, H, STRIP, K = 96, 256, 32, 4
rng = np.random.default_rng(1349)


def noise(w, h, cells):
    """Soft noise that closes around the tube."""
    cx, cy = cells
    g = rng.random((cy + 1, cx))
    g = np.concatenate([g, g[:, :1]], axis=1)
    y, x = np.mgrid[0:h, 0:w]
    fx, fy = x / w * cx, y / h * cy
    ix, iy = fx.astype(int), np.minimum(fy.astype(int), cy - 1)
    tx, ty = fx - ix, fy - iy
    tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
    return (g[iy, ix] * (1 - tx) + g[iy, ix + 1] * tx) * (1 - ty) + (g[iy + 1, ix] * (1 - tx) + g[iy + 1, ix + 1] * tx) * ty


def engraving():
    """Swirls and a running vine on the back (around u = 0), as a mask."""
    img = Image.new('L', (W * 2 * K, H * K), 0)                    # two widths, the back in the middle
    d = ImageDraw.Draw(img)
    mid = W * K

    def line(pts, width):
        d.line([(mid + x * K, y * K) for x, y in pts], fill=255, width=int(width * K), joint='curve')

    stem = [(7 * math.sin(y / 17.0) * (1 - y / 330), y) for y in range(14, 236, 2)]
    line(stem, 1.0)
    y, side = 24, 1
    while y < 220:
        size = 12.5 * (1 - y / 300)
        x0 = 7 * math.sin(y / 17.0) * (1 - y / 330)
        pts = []
        for i in range(60):                                        # a curl leaving the stem and rolling up
            t = i / 59
            r = size * (1 - t) ** 0.9 + 0.6
            a = math.pi * (0.5 + 3.3 * t)
            pts.append((x0 + side * (size * 0.95 + r * -math.sin(a) * 0.95), y + size * 0.3 - r * math.cos(a)))
        line(pts, 1.05)
        bx, by = mid + (x0 - side * size * .75) * K, (y + 3) * K
        d.ellipse([bx - 1.1 * K, by - 1.1 * K, bx + 1.1 * K, by + 1.1 * K], fill=255)
        y += size * 1.75 + 3
        side = -side
    a = np.asarray(img.resize((W * 2, H), Image.LANCZOS)).astype(float) / 255
    half = W // 2
    out = np.zeros((H, W))
    out[:, :half] = a[:, W:W + half]
    out[:, half:] = a[:, half:W]
    return np.clip(out * 1.35, 0, 1)


def skin(lines):
    y, x = np.mgrid[0:H, 0:W]
    under = 0.5 - 0.5 * np.cos(2 * np.pi * (x + 0.5) / W)           # 0 back, 1 underside
    grain = 0.5 * noise(W, H, (8, 20)) + 0.3 * noise(W, H, (16, 46)) + 0.2 * noise(W, H, (40, 110))
    back, lift = np.array([16, 19, 33.]), np.array([46, 54, 88.])
    pale, deep = np.array([124, 126, 152.]), np.array([70, 70, 98.])
    g = np.clip((grain - 0.28) * 2.0, 0, 1)[..., None]
    dark = back * (1 - g) + lift * g
    light = deep * (1 - g) + pale * g
    edge = np.clip((under + 0.10 * (noise(W, H, (10, 40)) - 0.5) - 0.70) / 0.10, 0, 1)[..., None]
    col = dark * (1 - edge) + light * edge
    edge = edge * np.clip((y / H - 0.10) / 0.08, 0, 1)[..., None]   # dark all round where it leaves the cloak
    col = dark * (1 - edge) + light * edge
    rings = (0.5 + 0.5 * np.sin(y / 2.6 + 1.5 * np.sin(x / W * 2 * np.pi)))[..., None]   # fine creases across the skin
    col *= 1 - 0.13 * rings * (1 - edge)
    col *= (1 - 0.22 * (y / H - 0.5))[..., None]
    groove = np.roll(lines, 1, axis=0)
    col *= 1 - 0.55 * groove[..., None]
    col = col * (1 - 0.72 * lines[..., None]) + np.array([150, 160, 196.]) * 0.72 * lines[..., None]
    return np.clip(col, 0, 255)


def sucker(n):
    y, x = np.mgrid[0:n, 0:n]
    r = np.hypot(x - n / 2 + .5, y - n / 2 + .5) / (n / 2)
    a = np.arctan2(y - n / 2 + .5, x - n / 2 + .5)
    rim, mouth, hole = np.array([176, 176, 200.]), np.array([86, 80, 112.]), np.array([20, 18, 34.])
    c = np.where((r > 0.60)[..., None], rim, mouth)
    c = np.where((r < 0.34)[..., None], hole, c)
    c = c * (1 - 0.18 * ((np.sin(a * 9) > 0.2) & (r > 0.34) & (r <= 0.60))[..., None])
    c = c * (1.05 - 0.22 * (y / n))[..., None]
    return np.dstack([np.clip(c, 0, 255), np.where(r <= 0.97, 255, 0)])


def gloss():
    n = 64
    y, x = np.mgrid[0:n, 0:n]
    nx, ny = (x + .5) / n * 2 - 1, 1 - (y + .5) / n * 2
    r = np.hypot(nx, ny)
    a = np.arctan2(ny, nx)
    z = np.sqrt(np.clip(1 - r * r, 0, 1))
    key = np.array([-0.50, 0.62, 0.60])
    key /= np.linalg.norm(key)
    d = nx * key[0] + ny * key[1] + z * key[2]
    # a hard white line, a soft sheen around it, a thin second line below, a cold rim
    hard = np.clip((d - 0.965) / 0.02, 0, 1) * (r < 1)
    sheen = np.clip((d - 0.55) / 0.45, 0, 1) ** 2 * 0.26
    low = np.exp(-((r - 0.80) / 0.035) ** 2) * np.clip(np.cos(a + 0.75), 0, 1) ** 1.5 * 0.62
    rim = np.clip((r - 0.78) / 0.22, 0, 1) ** 2 * 0.42
    alpha = np.clip(np.maximum.reduce([hard * 0.95, sheen, low, rim]), 0, 1)
    white, blue, cold = np.array([244, 248, 255.]), np.array([126, 146, 214.]), np.array([84, 104, 176.])
    col = np.where((rim > sheen)[..., None], cold, blue)
    col = np.where((low > np.maximum(sheen, rim))[..., None], np.array([196, 208, 244.]), col)
    col = np.where((hard > 0.3)[..., None], white, col)
    return np.dstack([col, alpha * 255])


def save(name, a):
    Image.fromarray(a.astype(np.uint8), 'RGBA').save(os.path.join(OUT, name))


lines = engraving()
full = np.zeros((H, W + STRIP, 4))
full[:, :W, :3] = skin(lines)
full[:, :W, 3] = 255
cup = Image.fromarray(sucker(STRIP).astype(np.uint8), 'RGBA').resize((STRIP, round(H / 12)), Image.LANCZOS)   # the mouth takes v 0..1/12
full[cup.height:, W:] = [118, 116, 144, 255]                        # the cup's wall
full[:cup.height, W:] = np.asarray(cup)
full[:cup.height, W:, 3] = np.where(full[:cup.height, W:, 3] > 127, 255, 0)
save('lord_tentacle.png', full)
save('lord_tentacle_gloss.png', gloss())
glow = np.asarray(Image.fromarray((lines * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(1.1))).astype(float) / 255
save('lord_tentacle_runes.png', np.dstack([np.full((H, W), 150), np.full((H, W), 176), np.full((H, W), 255),
                                           np.clip(lines * 0.9 + glow * 0.5, 0, 1) * 255]))
print('written to', os.path.normpath(OUT))


# ---- the Door's mark on the forehead (client/UniquenessLayer.mark): an arched double door of light, 64 x 80 -------------
def door_mark():
    from PIL import Image, ImageDraw, ImageFilter
    k, w, h = 8, 64, 80
    def arch(d, x0, y0, x1, y1, width):
        r = (x1 - x0) / 2
        d.arc([x0, y0, x1, y0 + 2 * r], 180, 360, fill=255, width=width)
        d.line([x0 + width / 2, y0 + r, x0 + width / 2, y1], fill=255, width=width)
        d.line([x1 - width / 2, y0 + r, x1 - width / 2, y1], fill=255, width=width)
    lines = Image.new("L", (w * k, h * k), 0)
    d = ImageDraw.Draw(lines)
    arch(d, 12 * k, 10 * k, 52 * k, 70 * k, 6 * k)
    arch(d, 20 * k, 19 * k, 44 * k, 66 * k, 3 * k)
    d.line([32 * k, 19 * k, 32 * k, 68 * k], fill=255, width=3 * k)
    d.line([8 * k, 71 * k, 56 * k, 71 * k], fill=255, width=5 * k)
    for x in (28, 36):
        d.ellipse([(x - 1.6) * k, 45 * k, (x + 1.6) * k, 48.2 * k], fill=255)
    lines = lines.resize((w, h), Image.LANCZOS)
    glow = lines.filter(ImageFilter.GaussianBlur(5))
    out = Image.new("RGBA", (w, h))
    for y in range(h):
        for x in range(w):
            a, g = lines.getpixel((x, y)) / 255, min(1, glow.getpixel((x, y)) / 255 * 2.2)
            q = max(a, 0.45 * g)                                          # RenderType.eyes adds it: black is nothing
            out.putpixel((x, y), (int(255 * (0.75 * a + 0.18 * q)), int(255 * (0.82 * a + 0.16 * q)), int(255 * q), 255))
    out.save("src/main/resources/assets/tensuralotm/textures/entity/door_mark.png")


door_mark()
