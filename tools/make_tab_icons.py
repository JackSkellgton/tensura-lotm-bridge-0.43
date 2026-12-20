"""Draws the 16x16 LOTM tab icons for Tensura's Status Menu (original pixel art, Tensura-like style:
dark outline, light-from-top shading). Run: python tools/make_tab_icons.py [preview.png]"""
import math
import os
import sys

from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "tensuralotm", "textures", "gui", "tabs")

PAL = {
    ".": None,
    "K": (27, 18, 38),      # outline
    "W": (236, 232, 244),   # white
    "w": (184, 176, 204),   # white shade
    "P": (176, 112, 255),   # purple light
    "p": (106, 47, 176),    # purple dark
    "k": (18, 10, 26),      # pupil
    "h": (255, 255, 255),   # highlight
    "G": (242, 200, 75),    # gold
    "g": (176, 128, 40),    # gold dark
    "o": (196, 138, 75),    # wood light
    "d": (130, 84, 40),     # wood dark
    "s": (214, 214, 230),   # string
    "f": (240, 200, 160),   # skin
    "r": (200, 50, 60),     # red
    "R": (120, 24, 36),     # red dark
    "I": (200, 206, 216),   # iron light
    "i": (130, 136, 150),   # iron dark
    "B": (122, 66, 36),     # book cover
    "b": (82, 42, 22),      # book cover dark
    "L": (244, 236, 210),   # page
    "l": (200, 188, 160),   # page shade
}

EYE = """
................
................
......KKKK......
....KKGGGGKK....
...KGgKKKKgGK...
..KgKWWWWWWKgK..
.KgKWWPhPPWWKgK.
KgKWWPpkkpPWWKgK
KgKwWPpkkpPWwKgK
.KgKwWPPPPWwKgK.
..KgKwwWWwwKgK..
...KGgKKKKgGK...
....KKGGGGKK....
......KKKK......
................
................
"""

MARIONETTE = """
.KKKKKKKKKKKKKK.
.KooooooooooooK.
.KddddKodKddddK.
..KKs.KodK.sKK..
....s.KdK..s....
....s..s...s....
....s.KKKK.s....
....sKffffKs....
....sKfkfkKs....
...KKKffffKKK...
..KppKKPPKKppK..
..KK.KPPPpK.KK..
.....KPppPK.....
.....KK..KK.....
.....Kp..pK.....
.....KK..KK.....
"""

HELMET = """
.......KKK......
......KrrRK.....
......KrRK......
....KKKKKKKK....
...KIIIIIIiiK...
..KIIIIIIIiiiK..
..KIIKKKKKKiiK..
..KIK......KiK..
..KIKKKKKKKKiK..
..KIIIKiiKIIiK..
..KIIIKiiKIiiK..
..KIIIKiiKiiiK..
...KIIKiiKiiK...
....KKiiiiKK....
......KKKK......
................
"""

BOOK = """
...........KK...
..........KGK...
.........KGgK...
..KKKKKKKKgKK...
.KBBBBBBBKKLK...
.KBbbbbbbBKLK...
.KBbGGGGbBKLK...
.KBbGggGbBKLK...
.KBbGGGGbBKLK...
.KBbbbbbbBKLK...
.KBbbbbbbBKLK...
.KBbbbbbbBKlK...
.KBBBBBBBBKlK...
.KbbbbbbbbbKK...
..KKKKKKKKKK....
................
"""

# the bridge's guide: an open book with a red ribbon
GUIDE = """
................
................
.KKKKKKKKKKKKKK.
.KpLLLLlKLLLLlK.
KPpLGGLlKLGGLlpK
KPpLLLLlKLLLLlpK
KPpLggLlKLggLlpK
KPpLLLLlKLLLLlpK
KPpLGGLlKLGGLlpK
KPpLLLLlKLLLLlpK
KPpLggLlKLrgLlpK
KPpLLLLlKLrLLlpK
KPppppppKprppppK
.KKKKKKKKKrKKKK.
..........R.....
................
"""

# the book itself, closed: a gold eye on a violet cover (the item in the hand)
GUIDEBOOK = """
................
..KKKKKKKKKKKK..
.KpPPPPPPPPPGgK.
.KpGPPPPPPPPGPK.
.KpPPPwwwwPPPPK.
.KpPPwKKKKwPPPK.
.KpPwKGGGGKwPPK.
.KpPwKGkhGKwPPK.
.KpPwKGkkGKwPPK.
.KpPPwKKKKwPPPK.
.KpPPPwwwwPPPPK.
.KpGPPPPPPPrGPK.
.KpPPPPPPPPrGgK.
.KLLLLLLLLLrLlK.
.KpppppppppRppK.
..KKKKKKKKKKKK..
"""


def grid(art):
    rows = [r for r in art.strip("\n").split("\n")]
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), [len(r) for r in rows]
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            c = PAL[ch]
            if c:
                im.putpixel((x, y), c + (255,))
    return im


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c)


def wheel():
    """Ability wheel: four coloured segments around a gold hub, light from the top."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    seg = [(230, 70, 80), (80, 140, 240), (90, 200, 110), (240, 200, 70)]
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            d = math.hypot(dx, dy)
            a = (math.degrees(math.atan2(dy, dx)) + 360 + 45) % 360
            light = 1.15 - (y / 15) * 0.45
            if d < 1.9:
                im.putpixel((x, y), shade(PAL["G"], light) + (255,))
            elif d < 2.8:
                im.putpixel((x, y), PAL["K"] + (255,))
            elif 4.9 <= d < 7.0:
                if min(a % 90, 90 - a % 90) < 9:
                    im.putpixel((x, y), PAL["K"] + (255,))
                else:
                    im.putpixel((x, y), shade(seg[int(a // 90)], light) + (255,))
            elif 4.1 <= d < 4.9 or 7.0 <= d < 7.9:
                im.putpixel((x, y), PAL["K"] + (255,))
            elif 2.8 <= d < 4.1 and (abs(dx) < 0.6 or abs(dy) < 0.6):
                im.putpixel((x, y), shade(PAL["g"], light) + (255,))
    return im


def gear():
    """LOTM options: a purple gear with a gold eye in the middle."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            d = math.hypot(dx, dy)
            a = math.degrees(math.atan2(dy, dx)) % 360
            tooth = ((a + 11.25) % 45) < 22.5
            outer = 7.7 if tooth else 6.0
            light = 1.2 - (y / 15) * 0.5
            if d < 2.2:
                c = PAL["k"] if d < 1.2 else PAL["G"]
                im.putpixel((x, y), c + (255,))
            elif d < 3.1:
                im.putpixel((x, y), PAL["K"] + (255,))
            elif d < outer - 0.9:
                im.putpixel((x, y), shade(PAL["P"] if y < 8 else PAL["p"], light) + (255,))
            elif d < outer:
                im.putpixel((x, y), PAL["K"] + (255,))
    im.putpixel((7, 6), PAL["h"] + (255,))
    return im


ICONS = {
    "pathway": grid(EYE),
    "wheel": wheel(),
    "marionettes": grid(MARIONETTE),
    "subordinates": grid(HELMET),
    "journal": grid(BOOK),
    "options": gear(),
    "guide": grid(GUIDE),
    "../../item/guidebook": grid(GUIDEBOOK),
}

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for name, im in ICONS.items():
        im.save(os.path.join(OUT, name + ".png"))
    if len(sys.argv) > 1:
        S = 10
        sheet = Image.new("RGBA", (len(ICONS) * (16 * S + 20), 16 * S), (52, 56, 70, 255))
        for i, im in enumerate(ICONS.values()):
            sheet.alpha_composite(im.resize((16 * S, 16 * S), Image.NEAREST), (i * (16 * S + 20), 0))
        sheet.save(sys.argv[1])
    print("wrote", len(ICONS), "icons to", os.path.abspath(OUT))
