"""Masal Dünyası mekânları (800x600) ve ana sayfa sahneleri (600x800) — gerçekçi vektör üslubu.

Derinlik: uzak katmanlar açık, mavimsi ve bulanık (hava perspektifi); yakın katmanlar koyu ve ayrıntılı.
Sahneler bu mekânları ve heroes.py'deki kahramanları yeniden kullanır.
"""
import math
import os
import random
import sys

from kit import Art, ell, circ, path, blob, ground, strokes, vol, eye, whiskers, mix
from heroes import tavsan, aslan, fil, head_shape, nose, mouth

W, H = 800, 600


# ---------------------------------------------------------------- doğa parçaları

def sky(a, stops, w=W, h=H):
    return f'<rect width="{w}" height="{h}" fill="{a.linear(stops)}"/>'


def sun(a, x, y, r, core="#fff6d8", halo="#ffd27a", rays=True):
    out = [circ(x, y, r * 5, a.radial([(0, halo, 0.55), (1, halo, 0)], cx="50%", cy="50%", r="50%")),
           circ(x, y, r * 1.8, a.radial([(0, "#fffbe8", 0.9), (1, halo, 0)], cx="50%", cy="50%", r="50%")),
           circ(x, y, r, core)]
    if rays:
        rnd = random.Random(int(x))
        for i in range(7):
            ang = math.radians(60 + i * 12 + rnd.uniform(-3, 3))
            L = 900
            w = rnd.uniform(0.02, 0.05)
            pts = [(x, y), (x + L * math.cos(ang - w), y + L * math.sin(ang - w)),
                   (x + L * math.cos(ang + w), y + L * math.sin(ang + w))]
            out.append(path("M" + " L".join(f"{px:.0f} {py:.0f}" for px, py in pts) + "Z", fill="#fff3cf",
                            extra=f' opacity="{rnd.uniform(0.08, 0.16):.2f}" filter="{a.blur(6)}"'))
    return "".join(out)


def hills(a, y, amp, top, bottom, seed, w=W, h=H, waves=3, sd=0):
    rnd = random.Random(seed)
    pts = []
    ph = [rnd.uniform(0, 6.28) for _ in range(waves)]
    for i in range(0, w + 21, 20):
        yy = y + sum(amp / (k + 1) * math.sin(i / (w / (k + 1.5)) * math.pi + ph[k]) for k in range(waves))
        pts.append(f"{i} {yy:.1f}")
    d = f"M0 {h} L" + " L".join(pts) + f" L{w} {h}Z"
    f = f' filter="{a.blur(sd)}"' if sd else ""
    return path(d, fill=a.linear([(0, top), (1, bottom)]), extra=f)


def foliage(a, cx, cy, r, pal, seed, n=46, squash=0.85):
    """Yaprak tacı: gölgeli yaprak kümeleri, ışık sol üstten. pal = (koyu, orta, açık, parlak)."""
    rnd = random.Random(seed)
    dark, mid, lightc, shine = pal
    out = [ell(cx, cy, r, r * squash, dark)]
    for _ in range(n):
        ang = rnd.uniform(0, 2 * math.pi)
        d = r * math.sqrt(rnd.uniform(0.05, 1)) * 0.82
        x, y = cx + d * math.cos(ang), cy + d * math.sin(ang) * squash
        rr = rnd.uniform(0.18, 0.3) * r
        lit = (-(x - cx) / r - (y - cy) / r) * 0.5 + 0.5  # sol üst = 1
        col = mix(dark, mid, min(1, lit * 1.3)) if lit < 0.6 else mix(mid, lightc, min(1, (lit - 0.6) / 0.4))
        out.append(circ(round(x, 1), round(y, 1), round(rr, 1), col))
        if lit > 0.62:
            out.append(circ(round(x - rr * 0.25, 1), round(y - rr * 0.3, 1), round(rr * 0.45, 1), shine,
                            ' opacity="0.55"'))
    crown = a.clip("".join(o for o in out if o.startswith("<circle") or o.startswith("<ellipse")))
    out.append(f'<g clip-path="{crown}">' + blob(a, cx + r * 0.3, cy + r * 0.45, r * 0.7, r * 0.4,
                                                  mix(dark, "#000000", 0.3), round(r * 0.2, 1), 0.45) + '</g>')
    return f'<g filter="{a.fur(round(max(4, r * 0.08), 1), 0.11, seed % 7)}">{"".join(out)}</g>'


def tree(a, x, base, h, r, pal, seed, trunk=("#7a5434", "#4a311d", "#9c7350")):
    tw = max(6, r * 0.16)
    bark = a.linear([(0, trunk[2]), (0.45, trunk[0]), (1, trunk[1])], 0, 0, 1, 0)
    t = (path(f"M{x - tw} {base} C{x - tw * 0.8} {base - h * 0.4} {x - tw * 0.6} {base - h * 0.7} {x - tw * 0.5} {base - h} "
              f"L{x + tw * 0.5} {base - h} C{x + tw * 0.6} {base - h * 0.7} {x + tw * 0.8} {base - h * 0.4} {x + tw} {base}Z",
              fill=bark)
         + path(f"M{x - tw * 0.6} {base - h * 0.75} Q{x - r * 0.4} {base - h * 0.95} {x - r * 0.55} {base - h * 1.05}",
                stroke=trunk[0], width=tw * 0.5)
         + path(f"M{x + tw * 0.5} {base - h * 0.7} Q{x + r * 0.35} {base - h * 0.9} {x + r * 0.5} {base - h * 1.0}",
                stroke=trunk[1], width=tw * 0.45)
         + "".join(path(f"M{x - tw * 0.3 + k * tw * 0.3} {base - 6} q-2 {-h * 0.15} 1 {-h * 0.3}", stroke=trunk[1],
                        width=1.2, extra=' opacity="0.45"') for k in range(3)))
    return (blob(a, x + r * 0.2, base + 4, r * 0.9, r * 0.14, "#1e3010", round(r * 0.08, 1), 0.35) + t
            + foliage(a, x, base - h - r * 0.55, r, pal, seed))


def grass(seed, y0, y1, n, colors, w=W, hmin=8, hmax=20, width=1.6):
    rnd = random.Random(seed)
    out = []
    for _ in range(n):
        x, y = rnd.uniform(-10, w + 10), rnd.uniform(y0, y1)
        k = (y - y0) / max(1, y1 - y0)
        L = (hmin + (hmax - hmin) * k) * rnd.uniform(0.7, 1.2)
        lean = rnd.uniform(-L * 0.4, L * 0.4)
        out.append(f'<path d="M{x:.1f} {y:.1f} q{lean * 0.3:.1f} {-L * 0.6:.1f} {lean:.1f} {-L:.1f}" '
                   f'stroke="{rnd.choice(colors)}" stroke-width="{width * (0.6 + k):.1f}" fill="none" stroke-linecap="round"/>')
    return "".join(out)


def flowers(seed, y0, y1, n, w=W, colors=("#f6f1ff", "#ffd23f", "#f48fb1", "#b39ddb", "#ff8a65")):
    rnd = random.Random(seed)
    out = []
    for _ in range(n):
        x, y = rnd.uniform(0, w), rnd.uniform(y0, y1)
        k = (y - y0) / max(1, y1 - y0)
        r = (2.5 + 5 * k) * rnd.uniform(0.8, 1.2)
        c = rnd.choice(colors)
        out.append(path(f"M{x:.1f} {y + r * 2:.1f} q1 {-r:.1f} 0 {-r * 2:.1f}", stroke="#4d7a2e", width=round(1 + k, 1)))
        out.append("".join(ell(round(x + r * 0.55 * math.cos(t), 1), round(y + r * 0.55 * math.sin(t), 1), round(r * 0.55, 1),
                               round(r * 0.38, 1), c, rot=round(math.degrees(t)), extra=' opacity="0.95"')
                           for t in [i * 2 * math.pi / 5 for i in range(5)]))
        out.append(circ(round(x, 1), round(y, 1), round(r * 0.3, 1), "#f2a81d" if c != "#ffd23f" else "#a8651a"))
    return "".join(out)


def mist(a, y, h, opacity=0.5, w=W):
    return (f'<rect x="-50" y="{y}" width="{w + 100}" height="{h}" fill="#ffffff" opacity="{opacity}" '
            f'filter="{a.blur(round(h * 0.3, 1))}"/>')


def cloud(a, cx, cy, w, h, seed, top="#ffffff", bottom="#d9d0e6", sd=2.5):
    rnd = random.Random(seed)
    g = a.linear([(0, top), (0.55, mix(top, bottom, 0.3)), (1, bottom)], 0, cy - h, 0, cy + h * 0.6, units=True)
    puffs = [ell(cx, cy + h * 0.25, w * 0.5, h * 0.35, g)]
    for _ in range(9):
        x = cx + rnd.uniform(-0.42, 0.42) * w
        r = h * rnd.uniform(0.35, 0.6) * (1 - abs(x - cx) / w * 0.8)
        y = cy + h * 0.2 - r * rnd.uniform(0.5, 0.9)
        puffs.append(circ(round(x, 1), round(y, 1), round(r, 1), g))
    return (f'<g filter="{a.blur(sd)}">{"".join(puffs)}</g>'
            + blob(a, cx - w * 0.15, cy - h * 0.25, w * 0.25, h * 0.2, "#ffffff", round(h * 0.15, 1), 0.6))


# ---------------------------------------------------------------- mekânlar

LEAF = ("#2f5a22", "#4f8a34", "#8cc15a", "#d6ef9a")
LEAF_FAR = ("#5f8a6a", "#7ca184", "#a9c6a8", "#d6e6d0")


def orman(a: Art):
    out = [sky(a, [(0, "#bfe0f2"), (0.55, "#f7ecd0"), (1, "#fbe3b4")]),
           sun(a, 560, 120, 34),
           cloud(a, 180, 110, 220, 60, 1, "#ffffff", "#e8e0d8"), cloud(a, 690, 70, 160, 44, 2, "#ffffff", "#ece4d8"),
           hills(a, 300, 26, "#a9c4c8", "#c9d8c0", 3, sd=2),
           "".join(foliage(a, x, 300 - (x % 3) * 6, 26 + (x % 5) * 3, LEAF_FAR, x, n=18) for x in range(20, 820, 46)),
           mist(a, 296, 40, 0.45),
           hills(a, 360, 22, "#8fbf5a", "#6ea33e", 4),
           tree(a, 640, 382, 70, 58, LEAF, 11), tree(a, 720, 392, 60, 46, LEAF, 12), tree(a, 560, 388, 54, 40, LEAF, 13),
           hills(a, 420, 16, "#7fb44a", "#5d9534", 5),
           path("M560 600 C540 540 600 500 700 470 C760 452 800 450 820 446 L820 470 C760 476 650 500 620 540 "
                "C600 566 620 590 640 600Z", fill=a.linear([(0, "#bfe6f5"), (1, "#5fa8cf")])),
           path("M600 560 q20 -8 40 -4 M640 520 q22 -10 44 -8 M700 488 q20 -6 40 -6", stroke="#ffffff", width=2,
                extra=' opacity="0.7"'),
           grass(21, 410, 600, 900, ["#4f8a2c", "#6aa83c", "#8cc45a", "#3d7322"]),
           tree(a, 120, 520, 150, 96, LEAF, 14),
           flowers(31, 440, 600, 160),
           mist(a, 560, 60, 0.12)]
    return "".join(out)


def castle(a, x, y, s=1.0, door_glow=True):
    """Bulutların üstünde taş şato; (x, y) kapının alt ortası."""
    def stone():
        return a.linear([(0, "#fbf3f7"), (0.5, "#e9d9e6"), (1, "#bda6c0")], 0, 0, 1, 0)

    def roof():
        return a.linear([(0, "#f2a5c4"), (0.5, "#d9709c"), (1, "#9e3f6c")], 0, 0, 1, 0)

    def tower(tx, ty, tw, th, rh):
        o = [f'<rect x="{tx - tw / 2}" y="{ty - th}" width="{tw}" height="{th}" fill="{stone()}"/>',
             path(f"M{tx - tw / 2 - 6} {ty - th} L{tx} {ty - th - rh} L{tx + tw / 2 + 6} {ty - th}Z", fill=roof()),
             path(f"M{tx} {ty - th - rh} l0 -22 l16 6 l-16 6", fill="#ffd45a", stroke="#8a6a4a", width=1.5)]
        for k in range(int(th // 26)):
            o.append(path(f"M{tx - tw / 2} {ty - th + 18 + k * 26} h{tw}", stroke="#c9b3c9", width=1,
                          extra=' opacity="0.7"'))
        wy = ty - th * 0.62
        o.append(path(f"M{tx - 7} {wy + 16} v-14 a7 7 0 0 1 14 0 v14Z", fill=a.linear([(0, "#fff1b0"), (1, "#f5b04a")])))
        o.append(blob(a, tx, wy + 8, 14, 14, "#ffd27a", 6, 0.5))
        return "".join(o)

    out = [f'<g transform="translate({x} {y}) scale({s}) translate({-x} {-y})">',
           tower(x - 110, y, 54, 190, 80) + tower(x + 110, y, 54, 190, 80) + tower(x, y - 120, 64, 150, 96),
           f'<rect x="{x - 90}" y="{y - 130}" width="180" height="130" fill="{stone()}"/>']
    for k in range(5):
        out.append(path(f"M{x - 90} {y - 110 + k * 24} h180", stroke="#c9b3c9", width=1, extra=' opacity="0.6"'))
        for j in range(6):
            out.append(path(f"M{x - 90 + (j + (k % 2) * 0.5) * 32} {y - 130 + k * 24} v24", stroke="#c9b3c9", width=1,
                            extra=' opacity="0.45"'))
    for j in range(7):
        out.append(f'<rect x="{x - 90 + j * 26}" y="{y - 146}" width="16" height="18" fill="{stone()}"/>')
    out.append(blob(a, x + 60, y - 50, 50, 70, "#9a7aa0", 18, 0.35))
    out.append(path(f"M{x - 30} {y} v-52 a30 30 0 0 1 60 0 v52Z", fill=a.linear([(0, "#a8744a"), (1, "#5e3a20")])))
    for k in (-15, 0, 15):
        out.append(path(f"M{x + k} {y} v-74", stroke="#4a2c16", width=1.6, extra=' opacity="0.6"'))
    out.append(circ(x + 18, y - 34, 3.5, "#ffd45a"))
    if door_glow:
        out.append(blob(a, x, y - 30, 40, 40, "#ffcf7a", 16, 0.25))
    out.append('</g>')
    return "".join(out)


def bulut(a: Art):
    out = [sky(a, [(0, "#8fa6e0"), (0.45, "#d9c2ea"), (0.8, "#fbd4d0"), (1, "#ffe6c4")])]
    rnd = random.Random(5)
    for _ in range(40):
        out.append(circ(round(rnd.uniform(0, 800)), round(rnd.uniform(0, 220)), round(rnd.uniform(0.6, 1.6), 1), "#ffffff",
                        f' opacity="{rnd.uniform(0.4, 0.9):.2f}"'))
    out.append(sun(a, 150, 120, 26, "#fff9ec", "#ffe0b8", rays=False))
    bands = "".join(path("M420 520 A250 250 0 0 1 920 520", stroke=c, width=12,
                         extra=f' opacity="0.45" transform="translate(0 {i * 11})"')
                    for i, c in enumerate(("#ff8a8a", "#ffc178", "#fff08a", "#9fe0a0", "#8fc8f0", "#b79cf0")))
    out.append(f'<g filter="{a.blur(1.2)}">{bands}</g>')
    out += [cloud(a, 650, 160, 260, 60, 7, "#ffffff", "#e6c9dc"), cloud(a, 100, 260, 240, 56, 8, "#ffffff", "#dcc4e4")]
    out.append(castle(a, 400, 400, 1.0))
    out += [cloud(a, 400, 470, 820, 150, 9, "#ffffff", "#d7c3e3", sd=3), cloud(a, 120, 560, 420, 120, 10, "#ffffff", "#cdb9dc"),
            cloud(a, 700, 570, 420, 120, 11, "#ffffff", "#cdb9dc"), cloud(a, 400, 620, 600, 110, 12, "#ffffff", "#d3c0e0")]
    return "".join(out)


def house(a, x, y, w, h, wall, roof):
    lit, shade = wall
    return "".join([
        f'<rect x="{x}" y="{y - h}" width="{w * 0.7}" height="{h}" fill="{lit}"/>',
        f'<rect x="{x + w * 0.7}" y="{y - h}" width="{w * 0.3}" height="{h}" fill="{shade}"/>',
        path(f"M{x - 6} {y - h} L{x + w * 0.35} {y - h - w * 0.45} L{x + w * 0.7 + 4} {y - h}Z",
             fill=a.linear([(0, roof[0]), (1, roof[1])])),
        path(f"M{x + w * 0.35} {y - h - w * 0.45} L{x + w + 6} {y - h - w * 0.45 + 8} L{x + w + 6} {y - h} "
             f"L{x + w * 0.7 + 4} {y - h}Z", fill=roof[1]),
        path(f"M{x + w * 0.2} {y - h * 0.35} h{w * 0.2} v{-h * 0.3} h{-w * 0.2}Z", fill="#6ab0d8"),
        path(f"M{x + w * 0.45} {y} v{-h * 0.5} h{w * 0.16} v{h * 0.5}Z", fill="#8a5a3a")])


def kumsal(a: Art):
    out = [sky(a, [(0, "#7cc0ea"), (0.6, "#cfe9f6"), (1, "#f6efdc")]),
           sun(a, 230, 110, 30, rays=False),
           cloud(a, 520, 90, 240, 50, 21, "#ffffff", "#dbe6ee"), cloud(a, 120, 160, 180, 40, 22, "#ffffff", "#dbe6ee"),
           f'<rect y="300" width="800" height="300" fill="{a.linear([(0, "#5aa7cf"), (0.5, "#3b88b8"), (1, "#7cc6d8")])}"/>',
           path("M0 300 L800 300", stroke="#e6f4fb", width=1.5, extra=' opacity="0.8"')]
    rnd = random.Random(4)
    for _ in range(90):
        x, y = rnd.uniform(0, 800), rnd.uniform(304, 430)
        L = 6 + (y - 300) * 0.25
        out.append(path(f"M{x:.0f} {y:.0f} h{L:.0f}", stroke="#ffffff", width=round(1 + (y - 300) / 120, 1),
                        extra=f' opacity="{rnd.uniform(0.25, 0.6):.2f}"'))
    out.append(blob(a, 230, 340, 40, 60, "#fff6d0", 14, 0.5))
    out.append(path("M0 300 C60 270 140 268 210 300Z", fill=a.linear([(0, "#7fa39a"), (1, "#9fbcb4")])))
    lx = 110
    out.append(path(f"M{lx - 10} 290 L{lx - 6} 214 L{lx + 6} 214 L{lx + 10} 290Z",
                    fill=a.linear([(0, "#ffffff"), (1, "#c9cfd6")], 0, 0, 1, 0)))
    for y in (236, 262):
        out.append(path(f"M{lx - 8.5} {y} L{lx + 8.5} {y} L{lx + 9} {y + 12} L{lx - 9} {y + 12}Z", fill="#d9483a"))
    out.append(path(f"M{lx - 9} 214 L{lx} 198 L{lx + 9} 214Z", fill="#b8322a") + circ(lx, 208, 4, "#ffe9a0"))
    for bx, by, s, sail in ((330, 352, 1.0, "#ffffff"), (470, 330, 0.7, "#ffd9a0")):
        out.append(path(f"M{bx - 28 * s} {by} L{bx + 28 * s} {by} L{bx + 18 * s} {by + 12 * s} L{bx - 18 * s} {by + 12 * s}Z",
                        fill="#8a4a2a"))
        out.append(path(f"M{bx} {by - 2} L{bx} {by - 56 * s} L{bx + 26 * s} {by - 6}Z",
                        fill=a.linear([(0, sail), (1, "#d9d2c6")], 0, 0, 1, 0)))
        out.append(path(f"M{bx - 2} {by - 50 * s} L{bx - 20 * s} {by - 6} L{bx - 2} {by - 6}Z", fill="#f2ede4"))
        out.append(path(f"M{bx - 30 * s} {by + 14 * s} h60", stroke="#ffffff", width=1.4, extra=' opacity="0.5"'))
    out.append(path("M440 400 C520 330 640 300 820 290 L820 440 L440 440Z", fill=a.linear([(0, "#8fbf6a"), (1, "#5f9a44")])))
    rnd = random.Random(7)
    for hx, hy, w, h in ((560, 362, 46, 36), (612, 346, 52, 42), (672, 336, 44, 34), (722, 326, 50, 40),
                         (590, 404, 54, 44), (652, 392, 48, 38), (714, 384, 56, 46), (770, 372, 44, 36)):
        walls = rnd.choice([("#fbf3e4", "#d9ccb6"), ("#f6e1c4", "#d2b896"), ("#e9f1f4", "#c2ced4")])
        roofs = rnd.choice([("#e2683e", "#a8401e"), ("#d9573a", "#9c341a"), ("#4f8fbf", "#2f5f86")])
        out.append(house(a, hx, hy, w, h, walls, roofs))
    out.append(foliage(a, 520, 380, 26, LEAF, 5, n=18) + foliage(a, 790, 330, 22, LEAF, 6, n=14))
    out.append(path("M0 470 C160 450 340 456 520 440 C640 430 740 436 820 430 L820 600 L0 600Z",
                    fill=a.linear([(0, "#f3dfae"), (1, "#e2c084")])))
    out.append(path("M0 470 C160 450 340 456 520 440 C640 430 740 436 820 430", stroke="#ffffff", width=6,
                    extra=' opacity="0.75"'))
    out.append(path("M0 478 C160 460 340 466 520 450 C640 440 740 446 820 440", stroke="#cfe9ee", width=4,
                    extra=' opacity="0.6"'))
    for k in range(9):
        y = 500 + k * 12
        out.append(path(f"M{-20 + (k % 2) * 30} {y} " + " ".join("q20 -4 40 0" for _ in range(22)), stroke="#d0ad72",
                        width=1.2, extra=' opacity="0.45"'))
    for x, y, c in ((150, 540, "#f6c2c2"), (420, 520, "#ffffff"), (640, 560, "#f2d8b8")):
        out.append(path(f"M{x - 8} {y} q8 -14 16 0Z", fill=c) + path(f"M{x - 4} {y} l4 -9 l4 9", stroke="#c99a8a", width=0.8))
    for x, y, s in ((560, 170, 1.0), (600, 150, 0.8), (660, 185, 0.7)):
        out.append(path(f"M{x - 12 * s} {y} q{6 * s} {-6 * s} {12 * s} 0 q{6 * s} {-6 * s} {12 * s} 0", stroke="#4a5866", width=2))
    return "".join(out)


PLACES = {
    "orman": (orman, "Çiçekli Orman: ağaçlar, dere ve çiçekli çayır"),
    "bulut": (bulut, "Bulut Şatosu: bulutların üstünde pembe kuleli şato ve gökkuşağı"),
    "kumsal": (kumsal, "Kumsal Köyü: deniz kıyısında renkli evler, fener ve yelkenliler"),
}


# ---------------------------------------------------------------- sahne parçaları

def place_in(fn, a, x_focus=400):
    s = 800 / 600
    tx = min(0.0, max(600 - 800 * s, 300 - x_focus * s))
    return f'<g transform="translate({tx:.1f} 0) scale({s:.4f})">{fn(a)}</g>'


def put(group, x, y, s, flip=False):
    f = " scale(-1 1) translate(-400 0)" if flip else ""
    return f'<g transform="translate({x - 200 * s:.1f} {y - 468 * s:.1f}) scale({s}){f}">{group}</g>'


def strawberry(a, x, y, s=1.0):
    berry = a.radial([(0, "#ff7a6a"), (0.55, "#e0281c"), (1, "#8e0f0a")], cx="38%", cy="35%")
    seeds = "".join(ell(round(x + dx * s, 1), round(y + dy * s, 1), round(1.1 * s, 2), round(1.6 * s, 2), "#ffe38a",
                        extra=' opacity="0.9"')
                    for dx, dy in ((-6, -2), (0, -4), (6, -2), (-4, 4), (3, 3), (-1, 9), (7, 6), (-8, 5)))
    return (path(f"M{x} {y + 17 * s} C{x - 16 * s} {y + 6 * s} {x - 14 * s} {y - 8 * s} {x - 8 * s} {y - 10 * s} "
                 f"Q{x} {y - 13 * s} {x + 8 * s} {y - 10 * s} C{x + 14 * s} {y - 8 * s} {x + 16 * s} {y + 6 * s} {x} {y + 17 * s}Z",
                 fill=berry) + seeds
            + path(f"M{x - 11 * s} {y - 9 * s} L{x - 3 * s} {y - 14 * s} L{x} {y - 20 * s} L{x + 3 * s} {y - 14 * s} "
                   f"L{x + 11 * s} {y - 9 * s} L{x + 3 * s} {y - 10 * s} L{x} {y - 6 * s} L{x - 3 * s} {y - 10 * s}Z",
                   fill=a.linear([(0, "#7cc04e"), (1, "#3e7a26")]))
            + ell(x - 5 * s, y - 3 * s, 3 * s, 4 * s, "#ffffff", extra=' opacity="0.35"'))


def basket(a, x, y, s=1.0):
    wicker = a.linear([(0, "#e0b070"), (1, "#a06a2c")])
    out = [blob(a, x, y + 32 * s, 52 * s, 8 * s, "#2a1c10", 5, 0.35),
           path(f"M{x - 40 * s} {y - 14 * s} Q{x} {y - 82 * s} {x + 40 * s} {y - 14 * s}", stroke="#8a5a26", width=7 * s),
           path(f"M{x - 40 * s} {y - 14 * s} Q{x} {y - 82 * s} {x + 40 * s} {y - 14 * s}", stroke="#d9a35f", width=3 * s,
                extra=' opacity="0.7"')]
    for dx, dy in ((-22, -22), (0, -28), (22, -22), (-10, -14), (12, -14)):
        out.append(strawberry(a, x + dx * s, y + dy * s, s))
    body = f"M{x - 46 * s} {y - 14 * s} L{x + 46 * s} {y - 14 * s} L{x + 36 * s} {y + 30 * s} L{x - 36 * s} {y + 30 * s}Z"
    clip = a.clip(path(body))
    weave = "".join(path(f"M{x - 50 * s} {y - 10 * s + k * 7 * s} h{100 * s}", stroke="#8a5a26", width=1.4 * s,
                         extra=' opacity="0.6"') for k in range(7))
    weave += "".join(path(f"M{x - 48 * s + k * 9 * s} {y - 14 * s} v{46 * s}", stroke="#f2c98a", width=1.2 * s,
                          extra=' opacity="0.5"') for k in range(11))
    out.append(f'<g clip-path="{clip}"><rect x="{x - 50 * s}" y="{y - 20 * s}" width="{100 * s}" height="{60 * s}" fill="{wicker}"/>'
               + weave + blob(a, x + 24 * s, y + 14 * s, 30 * s, 20 * s, "#5a3410", 8, 0.5) + '</g>')
    out.append(path(f"M{x - 48 * s} {y - 14 * s} h{96 * s}", stroke="#c78d46", width=5 * s))
    return "".join(out)


def fare(a):
    """Küçük gri fare (400x500 çerçeve, oturur)."""
    c = ("#b4b0ba", "#6f6a78", "#dedae2")
    out = [ground(a, rx=90),
           path("M260 450 C320 456 350 430 340 390 C336 372 350 360 362 366", stroke="#d8a6b2", width=6),
           vol(a, path("M200 260 C262 260 282 340 280 400 C278 452 248 470 200 470 C152 470 122 452 120 400 "
                       "C118 340 138 260 200 260Z"),
               (200, 365, 80, 105), *c, texture=strokes(3, (120, 260, 280, 470), 150, ["#8f8a98", "#eeeaf0"])),
           blob(a, 200, 380, 40, 60, "#f1eef2", 12, 0.7)]
    for cx in (130, 270):
        out.append(vol(a, circ(cx, 168, 54), (cx, 168, 54, 54), *c, fur_scale=3))
        out.append(ell(cx, 172, 36, 38, a.radial([(0, "#f9c8d0"), (1, "#d98a9a")]), extra=' opacity="0.95"'))
    out.append(vol(a, head_shape(200, 230, 66, 58, jaw=0.7), (200, 230, 66, 58), *c, fur_scale=3))
    out.append(eye(a, 172, 222, 12, "#2a1a1a", pupil=0.7))
    out.append(eye(a, 228, 222, 12, "#2a1a1a", pupil=0.7))
    out.append(nose(a, 200, 266, 8, 7, "#f4a6b2", "#cf6f80"))
    out.append(whiskers(188, 270, -1, color="#5a5560", opacity=0.5, length=56))
    out.append(whiskers(212, 270, 1, color="#5a5560", opacity=0.5, length=56))
    for x in (176, 224):
        out.append(vol(a, ell(x, 456, 16, 12), (x, 456, 16, 12), "#f2c4cc", "#c98a96", "#ffe2e8", fur=False))
    return "".join(out)


def sincap(a):
    """Kızıl sincap, gür kuyruk, patilerinde fındık (400x500 çerçeve)."""
    c = ("#c86a2c", "#7a3510", "#eba066")
    tail = "M250 450 C350 450 380 360 350 260 C330 190 270 150 240 190 C290 210 320 290 300 360 C290 400 260 420 240 430Z"
    out = [ground(a, rx=95),
           vol(a, path(tail), (310, 310, 70, 140), *c, fur_scale=10,
               texture=strokes(5, (240, 160, 380, 450), 200, ["#a24c18", "#f2b07a"], length=(10, 18), angle=(40, 140))),
           vol(a, path("M200 270 C252 270 270 340 268 396 C266 450 240 470 200 470 C160 470 134 450 132 396 "
                       "C130 340 148 270 200 270Z"),
               (200, 370, 68, 100), *c, texture=strokes(6, (132, 270, 268, 470), 140, ["#a24c18", "#f2b07a"])),
           vol(a, path("M200 300 C226 300 236 340 234 390 C232 430 220 450 200 450 C180 450 168 430 166 390 "
                       "C164 340 174 300 200 300Z"),
               (200, 375, 34, 75), "#f6e6d0", "#d3b896", "#ffffff", fur_scale=4)]
    for side in (-1, 1):
        out.append(vol(a, path(f"M{200 + side * 30} 186 L{200 + side * 44} 130 L{200 + side * 62} 190Z"),
                       (200 + side * 46, 160, 18, 30), *c, fur_scale=6))
    out.append(vol(a, head_shape(200, 226, 64, 56), (200, 226, 64, 56), *c, fur_scale=4))
    out.append(blob(a, 200, 256, 30, 20, "#f6e6d0", 6, 0.9))
    out.append(eye(a, 172, 218, 12, "#2a160c", pupil=0.7))
    out.append(eye(a, 228, 218, 12, "#2a160c", pupil=0.7))
    out.append(nose(a, 200, 252, 7, 6, "#5a3a30", "#1a0d08"))
    out.append(mouth(200, 257, "#4a2a1a", 8, 5))
    out.append(ell(200, 330, 16, 18, a.radial([(0, "#c88a4a"), (1, "#7a4a1e")])) + ell(200, 316, 15, 7, "#5a3a1a"))
    for side in (-1, 1):
        out.append(vol(a, ell(200 + side * 18, 336, 12, 10), (200 + side * 18, 336, 12, 10), *c, fur_scale=2))
    return "".join(out)


def kirpi(a):
    """Kirpi: dikenli sırt, açık kahve yüz (400x500 çerçeve, yandan)."""
    out = [ground(a, rx=120, cy=470)]
    rnd = random.Random(9)
    spines = []
    for _ in range(260):
        ang = rnd.uniform(math.pi * 1.02, math.pi * 1.98)
        r0 = rnd.uniform(40, 90)
        x0, y0 = 220 + r0 * math.cos(ang), 400 + r0 * 0.75 * math.sin(ang)
        L = rnd.uniform(26, 40)
        x1, y1 = x0 + L * math.cos(ang + 0.35), y0 + L * math.sin(ang + 0.35) * 0.9
        c = rnd.choice(["#4a3426", "#6b4a34", "#8a6a50", "#d9c3a6"])
        spines.append(f'<path d="M{x0:.1f} {y0:.1f} L{x1:.1f} {y1:.1f}" stroke="{c}" '
                      f'stroke-width="{rnd.uniform(2, 3.4):.1f}" stroke-linecap="round"/>')
    out.append(vol(a, ell(220, 412, 120, 70), (220, 412, 120, 70), "#6b4a34", "#3a2416", "#8a6a50", fur_scale=8))
    out.append("".join(spines))
    out.append(vol(a, path("M130 470 C110 440 100 400 118 380 C140 360 150 350 120 340 C96 334 74 360 66 384 "
                           "C58 410 76 440 96 456 C108 466 122 470 130 470Z"),
                   (100, 410, 46, 66), "#d8b892", "#9c7a54", "#f2dcbc", fur_scale=4))
    out.append(eye(a, 96, 386, 9, "#1a0d08", pupil=0.8))
    out.append(circ(66, 396, 7, "#1e1210") + circ(64, 393, 2, "#ffffff", ' opacity="0.6"'))
    for x in (150, 280):
        out.append(vol(a, ell(x, 470, 16, 8), (x, 470, 16, 8), "#c9a07a", "#8a6a4a", "#e6c8a2", fur=False))
    return "".join(out)


def kelebek(a, x, y, s, c1, c2):
    g = a.linear([(0, c1), (1, c2)])
    return (f'<g transform="translate({x} {y}) scale({s})">'
            + path("M0 0 C-14 -26 -34 -24 -30 -6 C-28 4 -12 6 0 2Z", fill=g)
            + path("M0 0 C14 -26 34 -24 30 -6 C28 4 12 6 0 2Z", fill=g)
            + path("M0 2 C-10 6 -22 18 -14 24 C-6 26 0 14 0 4Z", fill=c2)
            + path("M0 2 C10 6 22 18 14 24 C6 26 0 14 0 4Z", fill=c2)
            + circ(-18, -10, 3, "#ffffff", ' opacity="0.7"') + circ(18, -10, 3, "#ffffff", ' opacity="0.7"')
            + ell(0, 6, 2, 11, "#2a1e16") + path("M0 -4 q-4 -10 -8 -12 M0 -4 q4 -10 8 -12", stroke="#2a1e16", width=1)
            + '</g>')


def warm(a, opacity=0.14):
    g = a.radial([(0, "#ffd9a0", 0), (1, "#ff9a3c", 1)], cx="50%", cy="40%", r="75%")
    return f'<rect width="600" height="800" fill="{g}" opacity="{opacity}"/>'


def sahne_aile(a):
    return (place_in(orman, a, 300) + warm(a)
            + put(tavsan(a, scarf=("#f8c3d3", "#d9809e"), seed=21), 240, 712, 0.95)
            + put(tavsan(a, seed=22), 420, 730, 0.62)
            + kelebek(a, 470, 380, 1.3, "#ffd0e0", "#e87aa0") + kelebek(a, 120, 330, 1.0, "#fff0a0", "#f2b21e"))


def sahne_sepet(a):
    return (place_in(orman, a, 380) + warm(a, 0.1) + put(tavsan(a), 290, 735, 0.96)
            + basket(a, 450, 690, 1.25) + kelebek(a, 140, 420, 1.2, "#e6d6ff", "#9a7ae0"))


def sahne_kapi(a):
    return place_in(bulut, a, 400) + put(aslan(a), 230, 750, 0.86) + put(fare(a), 470, 745, 0.36)


def sahne_cayir(a):
    return (place_in(orman, a, 560) + warm(a, 0.1) + put(fil(a), 300, 748, 0.96)
            + kelebek(a, 470, 380, 1.4, "#ffd0e0", "#e87aa0") + kelebek(a, 150, 300, 1.1, "#fff0a0", "#f2b21e")
            + kelebek(a, 520, 520, 0.9, "#e6d6ff", "#9a7ae0"))


def sahne_paylasma(a):
    berries = "".join(strawberry(a, x, 716, 1.5) for x in (262, 300, 338, 376))
    return (place_in(orman, a, 160) + warm(a, 0.1) + put(tavsan(a), 150, 728, 0.7)
            + put(sincap(a), 505, 712, 0.5, flip=True)
            + ell(318, 728, 90, 16, "#ffffff", extra=' opacity="0.55"') + berries + put(kirpi(a), 470, 790, 0.42))


TALES = {
    "aile": (sahne_aile, "Pamuk, çiçekli çayırda annesinin yanında"),
    "sepet": (sahne_sepet, "Pamuk, yanında bir sepet çilekle ormanda"),
    "kapi": (sahne_kapi, "Leo, Bulut Şatosu'nun kapısında utangaç küçük bir fareyle karşılaşıyor"),
    "cayir": (sahne_cayir, "Fikri, kelebeklerin uçuştuğu çiçekli çayırda"),
    "paylasma": (sahne_paylasma, "Pamuk, sincap ve kirpi dört çileği paylaşıyor"),
}


def document(name, fn, title, w, h):
    a = Art(prefix=name + "-")
    body = fn(a)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" role="img" aria-labelledby="{name}-t">'
            f'<title id="{name}-t">{title}</title><defs>{"".join(a.defs)}</defs><g id="{name}">{body}</g></svg>')


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "svg"
    flat = len(sys.argv) > 2
    if not flat:
        os.makedirs(out + "/places", exist_ok=True)
        os.makedirs(out + "/tales", exist_ok=True)
    for n, (fn, t) in PLACES.items():
        p = f"{out}/place-{n}.svg" if flat else f"{out}/places/{n}.svg"
        open(p, "w", encoding="utf-8").write(document(n, fn, t, W, H))
    for n, (fn, t) in TALES.items():
        p = f"{out}/tale-{n}.svg" if flat else f"{out}/tales/{n}.svg"
        open(p, "w", encoding="utf-8").write(document(n, fn, t, 600, 800))
    print("ok", len(PLACES), len(TALES))
