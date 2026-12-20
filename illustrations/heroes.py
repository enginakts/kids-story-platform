"""Masal Dünyası kahramanları — gerçekçi vektör üslubu (400x500, şeffaf zemin, oturur poz, ışık sol üstten)."""
from kit import Art, ell, circ, path, blob, ground, strokes, vol, eye, whiskers, knit, mix

WHITE_FUR = ("#f3efe8", "#bfb3a5", "#ffffff")


def tavsan(a: Art, scarf=("#8cc0ea", "#3f7fc0"), seed=1):
    """Pamuk: beyaz tavşan, mavi örgü atkı."""
    base, dark, light = WHITE_FUR
    fur_tex = strokes(seed, (90, 240, 310, 480), 260, ["#cfc4b6", "#ffffff", "#b9ac9c"], angle=(70, 110))
    head_tex = strokes(seed + 1, (120, 150, 280, 290), 200, ["#d3c8bb", "#ffffff"], length=(5, 9), angle=(60, 120))
    s_light, s_dark = scarf
    scarf_fill = a.linear([(0, s_light), (1, s_dark)])
    out = [ground(a)]
    # kulaklar (arkada)
    for cx, cy, rot in ((166, 108, -9), (236, 102, 11)):
        out.append(vol(a, ell(cx, cy, 25, 92, rot=rot), (cx, cy, 25, 92), base, dark, light,
                       texture=strokes(seed + cx, (cx - 30, cy - 95, cx + 30, cy + 95), 70, ["#d6cbbd", "#ffffff"],
                                       length=(5, 9))))
        inner = a.linear([(0, "#f6c9c4"), (0.6, "#eaa3a6"), (1, "#d98d94")])
        out.append(ell(cx + (2 if rot < 0 else -2), cy + 8, 12, 70, inner, rot, ' opacity="0.95"'))
        out.append(path(f"M{cx} {cy - 50} Q{cx + 3} {cy} {cx - 1} {cy + 60}", stroke="#c97c86", width=1.2,
                        extra=f' opacity="0.5" transform="rotate({rot} {cx} {cy})"'))
    # arka bacaklar ve gövde
    for cx in (122, 278):
        out.append(vol(a, ell(cx, 418, 50, 50), (cx, 418, 50, 50), base, dark, light, texture=fur_tex))
    body = "M200 250 C268 250 298 330 296 392 C294 452 258 472 200 472 C142 472 106 452 104 392 C102 330 132 250 200 250Z"
    out.append(vol(a, path(body), (200, 362, 98, 112), base, dark, light, texture=fur_tex, deep="#9c8e7f"))
    out.append(blob(a, 200, 340, 52, 62, "#ffffff", 14, 0.7))
    # ayaklar
    for cx in (112, 288):
        out.append(vol(a, ell(cx, 463, 42, 12), (cx, 463, 42, 12), base, dark, light))
    for cx in (176, 224):
        out.append(vol(a, ell(cx, 452, 19, 16), (cx, 452, 19, 16), base, dark, light))
        out.append(path(f"M{cx - 6} 460 L{cx - 6} 466 M{cx + 6} 460 L{cx + 6} 466", stroke="#b0a294", width=1.2))
    # atkı: boyun bandı ve sarkan uç
    band = "M126 270 Q200 304 274 270 L280 300 Q200 338 120 300Z"
    end = "M224 298 L262 292 L270 384 L234 390Z"
    for d, box in ((end, (248, 340, 24, 48)), (band, (200, 292, 80, 32))):
        clip = a.clip(path(d))
        out.append(f'<g clip-path="{clip}"><rect x="100" y="250" width="200" height="160" fill="{scarf_fill}"/>'
                   + knit((box[0] - box[2] - 10, box[1] - box[3] - 10, box[0] + box[2] + 10, box[1] + box[3] + 10),
                          mix(s_light, "#ffffff", 0.5))
                   + blob(a, box[0] + box[2] * 0.4, box[1] + box[3] * 0.5, box[2] * 0.8, box[3] * 0.6, s_dark, 8, 0.8)
                   + '</g>')
    out.append(path("M238 390 L236 404 M248 389 L248 404 M258 388 L260 402 M267 386 L270 400", stroke=s_dark,
                    width=4))
    # baş
    head = ("M200 150 C252 150 278 184 280 222 C282 254 262 282 232 290 C212 296 188 296 168 290 "
            "C138 282 118 254 120 222 C122 184 148 150 200 150Z")
    out.append(vol(a, path(head), (200, 222, 80, 72), base, dark, light, texture=head_tex, fur_scale=5))
    out.append(blob(a, 200, 262, 36, 22, "#ffffff", 7, 0.9))       # ağız çevresi
    out.append(blob(a, 168, 186, 30, 20, "#ffffff", 9, 0.6))
    # gözler (yanlarda, iri ve koyu)
    out.append(eye(a, 160, 214, 13.5, "#5a3521", pupil=0.55))
    out.append(eye(a, 240, 214, 13.5, "#5a3521", pupil=0.55))
    # burun ve ağız
    out.append(path("M191 244 Q200 239 209 244 Q205 253 200 255 Q195 253 191 244Z",
                    fill=a.linear([(0, "#f2b6bb"), (1, "#d98a93")])))
    out.append(path("M200 255 L200 263 M200 263 Q193 270 186 266 M200 263 Q207 270 214 266", stroke="#8d6f69",
                    width=1.8))
    out.append(whiskers(184, 256, -1, color="#ffffff") + whiskers(216, 256, 1, color="#ffffff"))
    out.append(whiskers(184, 258, -1, color="#9b8d80", opacity=0.35, length=60))
    out.append(whiskers(216, 258, 1, color="#9b8d80", opacity=0.35, length=60))
    return "".join(out)


def aslan(a: Art, seed=2):
    """Leo: yavru aslan, altın yele, kırmızı papyon."""
    import math
    base, dark, light = "#d9a253", "#9c6224", "#f5d28f"
    tex = strokes(seed, (90, 240, 310, 480), 240, ["#b9813a", "#f0c97c", "#a46a2a"], angle=(75, 105))
    out = [ground(a)]
    # kuyruk
    out.append(path("M282 452 C330 452 352 420 344 378", stroke=a.linear([(0, "#c78d42"), (1, "#a86f2c")]),
                    width=13))
    out.append(vol(a, ell(344, 366, 14, 20, rot=-15), (344, 366, 14, 20), "#6b3f19", "#3f230c", "#8d5a2c",
                   fur_scale=8))
    # gövde ve arka bacaklar
    for cx in (128, 272):
        out.append(vol(a, ell(cx, 422, 46, 46), (cx, 422, 46, 46), base, dark, light, texture=tex))
    body = "M200 262 C262 262 290 336 288 396 C286 452 254 472 200 472 C146 472 114 452 112 396 C110 336 138 262 200 262Z"
    out.append(vol(a, path(body), (200, 366, 90, 106), base, dark, light, texture=tex, deep="#7a4818"))
    out.append(blob(a, 200, 360, 40, 70, "#f6e2b8", 14, 0.75))
    # ön bacaklar
    for x in (170, 230):
        leg = f"M{x - 18} 350 C{x - 20} 400 {x - 20} 440 {x - 18} 456 L{x + 18} 456 C{x + 20} 430 {x + 18} 390 {x + 16} 350Z"
        out.append(vol(a, path(leg), (x, 400, 20, 56), base, dark, light, texture=tex, fur_scale=4))
        out.append(vol(a, ell(x, 458, 22, 13), (x, 458, 22, 13), "#efd29a", "#b98a4a", "#fff0cc", fur_scale=3))
        out.append(path(f"M{x - 7} 462 L{x - 7} 469 M{x} 463 L{x} 470 M{x + 7} 462 L{x + 7} 469", stroke="#8a5a26",
                        width=1.4))
    out.append(blob(a, 200, 350, 78, 26, base, 10, 1.0))             # bacakların gövdeye karışması
    out.append(blob(a, 200, 420, 8, 40, "#7a4818", 6, 0.45))         # bacak arası gölge
    # yele: başın arkasında sivri tutamlar
    mane = []
    rnd = __import__("random").Random(seed)
    for i in range(34):
        ang = i * 2 * math.pi / 34 + rnd.uniform(-0.05, 0.05)
        r0, r1 = 64, rnd.uniform(108, 122)
        w = 0.17
        p1 = (200 + r0 * math.cos(ang - w), 220 + r0 * 0.95 * math.sin(ang - w))
        p2 = (200 + r1 * math.cos(ang), 220 + r1 * 0.95 * math.sin(ang))
        p3 = (200 + r0 * math.cos(ang + w), 220 + r0 * 0.95 * math.sin(ang + w))
        c = rnd.choice(["#b86f22", "#c98330", "#a35c1a", "#d8953c"])
        mane.append(path(f"M{p1[0]:.1f} {p1[1]:.1f} Q{(p1[0]+p2[0])/2+4:.1f} {(p1[1]+p2[1])/2:.1f} {p2[0]:.1f} {p2[1]:.1f} "
                         f"Q{(p3[0]+p2[0])/2-4:.1f} {(p3[1]+p2[1])/2:.1f} {p3[0]:.1f} {p3[1]:.1f}Z", fill=c))
    mclip = a.clip("".join(mane) + circ(200, 222, 100))
    out.append(f'<g filter="{a.fur(7, 0.07)}">{circ(200, 222, 96, "#a9621d")}{"".join(mane)}'
               + f'<g clip-path="{mclip}">' + blob(a, 236, 268, 70, 50, "#6e3a0f", 16, 0.6)
               + blob(a, 160, 170, 60, 40, "#e7ab55", 14, 0.6) + '</g></g>')
    # kulaklar
    for cx in (146, 254):
        out.append(vol(a, circ(cx, 168, 22), (cx, 168, 22, 22), "#c98d45", "#8a5220", "#e6b46a", fur_scale=3))
        out.append(blob(a, cx, 172, 11, 10, "#5a3414", 4, 0.8))
    # baş
    head = "M200 160 C246 160 270 192 270 226 C270 262 244 290 200 290 C156 290 130 262 130 226 C130 192 154 160 200 160Z"
    out.append(vol(a, path(head), (200, 225, 70, 65), base, dark, light,
                   texture=strokes(seed + 3, (130, 160, 270, 290), 160, ["#b9813a", "#f3cf8a"], length=(4, 8),
                                   angle=(60, 120)), fur_scale=4))
    # göz pınarından inen koyu çizgiler
    out.append(path("M182 222 Q186 238 190 248", stroke="#5c3412", width=2.4, extra=' opacity="0.5"'))
    out.append(path("M218 222 Q214 238 210 248", stroke="#5c3412", width=2.4, extra=' opacity="0.5"'))
    out.append(blob(a, 200, 205, 16, 26, "#f3d6a0", 6, 0.7))       # alın ışığı
    # ağız bölgesi
    for cx in (186, 214):
        out.append(vol(a, ell(cx, 256, 22, 17), (cx, 256, 22, 17), "#f4e4c4", "#cbb08a", "#ffffff", fur_scale=3))
        for dx, dy in ((-8, -2), (-2, 4), (6, 0)):
            out.append(circ(cx + (dx if cx < 200 else -dx), 256 + dy, 1.4, "#6b4a2a", ' opacity="0.6"'))
    out.append(vol(a, ell(200, 278, 16, 10), (200, 278, 16, 10), "#efe0c2", "#c4a882", "#ffffff", fur_scale=2))
    # burun
    out.append(path("M188 236 Q200 230 212 236 Q209 247 200 252 Q191 247 188 236Z",
                    fill=a.linear([(0, "#c9786b"), (1, "#8e4a42")])))
    out.append(ell(196, 238, 5, 2.5, "#f0b2a6", extra=' opacity="0.7"'))
    out.append(path("M200 252 L200 262 M200 262 Q193 268 185 266 M200 262 Q207 268 215 266", stroke="#5c3a26",
                    width=1.8))
    # gözler: kehribar
    out.append(eye(a, 172, 214, 12, "#d9921f", almond=True, lid=0.15))
    out.append(eye(a, 228, 214, 12, "#d9921f", almond=True, lid=0.15))
    out.append(whiskers(178, 260, -1, color="#fff6e0", opacity=0.7, length=48))
    out.append(whiskers(222, 260, 1, color="#fff6e0", opacity=0.7, length=48))
    # kırmızı papyon
    bow = a.linear([(0, "#e8473a"), (1, "#a31d17")])
    out.append(f'<g>{path("M200 300 L160 282 Q152 302 160 322 Z", fill=bow)}'
               f'{path("M200 300 L240 282 Q248 302 240 322 Z", fill=bow)}'
               f'{path("M168 290 Q178 300 170 314 M232 290 Q222 300 230 314", stroke="#7c120e", width=1.6, extra=" opacity=0.6")}'
               f'{ell(200, 301, 11, 13, a.linear([(0, "#f0574a"), (1, "#a31d17")]))}'
               f'{ell(197, 296, 4, 3, "#ffffff", extra=" opacity=0.45")}</g>')
    return "".join(out)


# ---------------------------------------------------------------- ortak oturan gövde

def sitter(a, c, tex, *, w=90, top=262, haunch=46, legs=(170, 230), paw=None, leg_w=19, tail=None):
    """Oturan dört ayaklı: arka bacaklar, gövde, ön bacaklar ve patiler. c = (taban, koyu, açık)."""
    base, dark, light = c
    out = []
    if tail:
        out.append(tail)
    for cx in (200 - w * 0.8, 200 + w * 0.8):
        out.append(vol(a, ell(cx, 422, haunch, haunch), (cx, 422, haunch, haunch), base, dark, light, texture=tex))
    body = (f"M200 {top} C{200 + w * 0.69} {top} {200 + w} {top + 74} {200 + w * 0.98} {top + 134} "
            f"C{200 + w * 0.95} {top + 190} {200 + w * 0.6} 472 200 472 C{200 - w * 0.6} 472 {200 - w * 0.95} {top + 190} "
            f"{200 - w * 0.98} {top + 134} C{200 - w} {top + 74} {200 - w * 0.69} {top} 200 {top}Z")
    out.append(vol(a, path(body), (200, (top + 472) / 2, w, (472 - top) / 2), base, dark, light, texture=tex,
                   deep=mix(dark, "#000000", 0.25)))
    pb, pd, pl = paw or (light, base, mix(light, "#ffffff", 0.4))
    for x in legs:
        leg = (f"M{x - leg_w} 350 C{x - leg_w - 2} 400 {x - leg_w - 2} 440 {x - leg_w} 456 L{x + leg_w} 456 "
               f"C{x + leg_w + 2} 430 {x + leg_w} 390 {x + leg_w - 2} 350Z")
        out.append(vol(a, path(leg), (x, 400, leg_w, 56), base, dark, light, texture=tex, fur_scale=4))
        out.append(vol(a, ell(x, 458, leg_w + 3, 13), (x, 458, leg_w + 3, 13), pb, pd, pl, fur_scale=3))
        out.append(path(f"M{x - 7} 462 L{x - 7} 469 M{x} 463 L{x} 470 M{x + 7} 462 L{x + 7} 469",
                        stroke=mix(pd, "#000000", 0.4), width=1.3, extra=' opacity="0.6"'))
    out.append(blob(a, 200, 350, w * 0.85, 26, base, 10, 1.0))
    out.append(blob(a, 200, 420, 8, 40, mix(dark, "#000000", 0.3), 6, 0.4))
    return "".join(out)


def head_shape(cx, cy, rx, ry, jaw=1.0):
    """Yanakları biraz geniş, çenesi yuvarlak baş."""
    return path(f"M{cx} {cy - ry} C{cx + rx * 0.72} {cy - ry} {cx + rx} {cy - ry * 0.45} {cx + rx} {cy + ry * 0.05} "
                f"C{cx + rx} {cy + ry * 0.55} {cx + rx * 0.55 * jaw} {cy + ry} {cx} {cy + ry} "
                f"C{cx - rx * 0.55 * jaw} {cy + ry} {cx - rx} {cy + ry * 0.55} {cx - rx} {cy + ry * 0.05} "
                f"C{cx - rx} {cy - ry * 0.45} {cx - rx * 0.72} {cy - ry} {cx} {cy - ry}Z")


def nose(a, cx, cy, w, h, c1, c2):
    return (path(f"M{cx - w} {cy - h * 0.3} Q{cx} {cy - h * 0.75} {cx + w} {cy - h * 0.3} Q{cx + w * 0.6} {cy + h * 0.55} "
                 f"{cx} {cy + h * 0.7} Q{cx - w * 0.6} {cy + h * 0.55} {cx - w} {cy - h * 0.3}Z",
                 fill=a.linear([(0, c1), (1, c2)]))
            + ell(cx - w * 0.3, cy - h * 0.2, w * 0.3, h * 0.15, "#ffffff", extra=' opacity="0.35"'))


def mouth(cx, cy, color="#3a2a22", w=12, drop=8):
    return path(f"M{cx} {cy} L{cx} {cy + drop} M{cx} {cy + drop} Q{cx - w * 0.55} {cy + drop + 6} {cx - w} {cy + drop + 3} "
                f"M{cx} {cy + drop} Q{cx + w * 0.55} {cy + drop + 6} {cx + w} {cy + drop + 3}", stroke=color, width=1.8)


def pointed_ear(a, cx, cy, side, c, inner, h=62, w=36, tilt=14):
    base, dark, light = c
    tip = (cx + side * tilt, cy - h)
    d = f"M{cx - w} {cy + 10} Q{cx - w * 0.6} {cy - h * 0.6} {tip[0]} {tip[1]} Q{cx + w * 0.7} {cy - h * 0.5} {cx + w} {cy + 12}Z"
    di = (f"M{cx - w * 0.55} {cy + 4} Q{cx - w * 0.3} {cy - h * 0.5} {tip[0] * 0.9 + cx * 0.1} {tip[1] + 14} "
          f"Q{cx + w * 0.4} {cy - h * 0.4} {cx + w * 0.55} {cy + 6}Z")
    return (vol(a, path(d), (cx, cy - h * 0.4, w, h * 0.6), base, dark, light, fur_scale=4)
            + path(di, fill=a.linear([(0, inner[0]), (1, inner[1])]), extra=' opacity="0.9"')
            + strokes(int(cx), (cx - w * 0.4, cy - h * 0.5, cx + w * 0.4, cy), 25, ["#ffffff", "#f3ece2"],
                      length=(6, 12), angle=(240, 300), opacity=0.5))


# ---------------------------------------------------------------- kahramanlar

def kedi(a: Art, seed=4):
    """Beyaz patili turuncu tekir kedi, yeşil gözler."""
    c = ("#e8954a", "#a8561e", "#f8c48b")
    tex = strokes(seed, (90, 240, 310, 480), 240, ["#c96f2c", "#f7c58e", "#b25a1f"], angle=(75, 105))
    tail = path("M280 458 C340 462 362 420 350 360 C346 340 336 330 330 334", stroke=a.linear([(0, "#e08c43"), (1, "#b8632a")]),
                width=16) + path("M352 392 l12 -4 M348 372 l12 -6 M342 352 l11 -7", stroke="#9c4c16", width=4, extra=' opacity="0.7"')
    out = [ground(a), sitter(a, c, tex, w=84, top=268, haunch=44, paw=("#fbf7f1", "#d9cfc3", "#ffffff"), tail=tail)]
    # gövde çizgileri ve göğüs
    out.append(blob(a, 200, 330, 34, 52, "#fbf2e6", 10, 0.85))
    for y in (300, 330, 360):
        out.append(path(f"M{136} {y + 34} Q{148} {y + 24} {158} {y + 36} M{264} {y + 34} Q{252} {y + 24} {242} {y + 36}",
                        stroke="#a3501a", width=6, extra=' opacity="0.45"'))
    for cx, side in ((148, -1), (252, 1)):
        out.append(pointed_ear(a, cx, 176, side, c, ("#f6c1b8", "#de8f86"), h=64, w=34, tilt=10))
    out.append(vol(a, head_shape(200, 222, 76, 64), (200, 222, 76, 64), *c,
                   texture=strokes(seed + 1, (124, 158, 276, 286), 160, ["#c96f2c", "#fbd3a3"], length=(4, 8),
                                   angle=(60, 120)), fur_scale=4))
    # alın çizgileri (M deseni)
    out.append(path("M180 168 Q186 186 184 200 M200 162 L200 196 M220 168 Q214 186 216 200", stroke="#a24e18",
                    width=5, extra=' opacity="0.55"'))
    out.append(path("M126 224 Q140 222 150 230 M274 224 Q260 222 250 230 M128 240 Q142 238 152 244 M272 240 Q258 238 248 244",
                    stroke="#a24e18", width=4, extra=' opacity="0.45"'))
    out.append(blob(a, 200, 258, 40, 26, "#fff8ef", 8, 0.95))
    out.append(eye(a, 172, 218, 14, "#7fae3c", almond=True, slit=True, lid=0.1))
    out.append(eye(a, 228, 218, 14, "#7fae3c", almond=True, slit=True, lid=0.1))
    out.append(nose(a, 200, 246, 8, 9, "#f2a6a0", "#c76d6d"))
    out.append(mouth(200, 252, "#6e4a3e", 11, 6))
    out.append(whiskers(182, 256, -1, length=72) + whiskers(218, 256, 1, length=72))
    return "".join(out)


def kopek(a: Art, seed=5):
    """Kırmızı sırt çantalı av köpeği yavrusu (beagle): kahve-beyaz, sarkık kulaklar."""
    c = ("#c8874e", "#7e4a22", "#e7b27b")
    white = ("#f6f1ea", "#c8bdb0", "#ffffff")
    tex = strokes(seed, (90, 240, 310, 480), 200, ["#a86a36", "#e2b07e"], angle=(75, 105), length=(5, 9))
    bag = a.linear([(0, "#e0463a"), (1, "#9e2219")])
    out = [ground(a)]
    # çanta (arkadan yanlara taşar)
    out.append(path("M104 300 Q100 260 140 256 L260 256 Q300 260 296 300 L300 410 Q298 430 270 432 L130 432 Q102 430 100 410Z",
                    fill=bag))
    out.append(blob(a, 260, 380, 40, 50, "#6e140e", 14, 0.6))
    out.append(sitter(a, c, tex, w=84, top=268, haunch=44, paw=white))
    out.append(vol(a, path("M200 290 C232 290 246 330 244 380 C242 430 226 460 200 460 C174 460 158 430 156 380 C154 330 168 290 200 290Z"),
                   (200, 375, 44, 85), *white, texture=strokes(seed + 2, (156, 290, 244, 460), 90, ["#d9cfc2", "#ffffff"]),
                   fur_scale=4))
    # çanta askıları
    for x, k in ((150, -1), (250, 1)):
        out.append(path(f"M{x} 280 Q{x + k * 6} 330 {x + k * 2} 380", stroke="#b52a20", width=14))
        out.append(path(f"M{x} 282 Q{x + k * 6} 330 {x + k * 2} 378", stroke="#e86a5c", width=2, extra=' opacity="0.6"'))
        out.append(path(f"M{x - 9} 340 h18", stroke="#d9b45a", width=4))
    # baş ve beyaz alın şeridi
    out.append(vol(a, head_shape(200, 216, 72, 66), (200, 216, 72, 66), *c,
                   texture=strokes(seed + 1, (128, 150, 272, 282), 120, ["#a86a36", "#e9bb89"], length=(4, 7)), fur_scale=3))
    out.append(vol(a, path("M200 168 C214 168 216 200 222 226 C230 252 236 270 220 282 L180 282 C164 270 170 252 178 226 C184 200 186 168 200 168Z"),
                   (200, 230, 30, 60), *white, fur_scale=3))
    out.append(vol(a, ell(200, 262, 40, 28), (200, 262, 40, 28), *white, fur_scale=3))
    # sarkık kulaklar
    for side in (-1, 1):
        x = 200 + side * 70
        ear = (f"M{x - side * 10} 176 C{x + side * 34} 178 {x + side * 40} 230 {x + side * 34} 284 "
               f"C{x + side * 30} 304 {x + side * 6} 306 {x - side * 4} 288 C{x - side * 12} 250 {x - side * 16} 210 {x - side * 10} 176Z")
        out.append(vol(a, path(ear), (x + side * 14, 240, 26, 64), "#8a5428", "#4e2a10", "#b0763e", fur_scale=3,
                       light_pos=(-0.2 * side, -0.4)))
    out.append(eye(a, 174, 216, 13, "#6b3e1c", lid=0.05))
    out.append(eye(a, 226, 216, 13, "#6b3e1c", lid=0.05))
    out.append(nose(a, 200, 252, 13, 10, "#4a3530", "#1a100d"))
    out.append(mouth(200, 259, "#3b2a24", 13, 7))
    out.append(path("M196 276 Q200 290 206 276Z", fill="#e7808a"))
    for dx in (-18, -12, 12, 18):
        out.append(circ(200 + dx, 264 + abs(dx) * 0.2, 1.4, "#8c7f74"))
    return "".join(out)


def ayi(a: Art, seed=6):
    """Yıldızlı lacivert pijamalı kahverengi ayı yavrusu."""
    c = ("#8a5a36", "#4b2d16", "#b5845a")
    tex = strokes(seed, (110, 150, 290, 300), 140, ["#6e4426", "#b08458"], length=(4, 8), angle=(60, 120))
    pj = ("#2f4a8a", "#16234a", "#4d6db8")
    out = [ground(a)]
    # pijama: gövde, kollar, bacaklar
    pt = strokes(seed + 3, (100, 270, 300, 470), 60, ["#4a64a6"], length=(10, 18), opacity=0.25)
    out.append(sitter(a, pj, pt, w=92, top=270, haunch=48, paw=c, leg_w=21))
    import math
    rnd = __import__("random").Random(seed)
    stars = []
    for x, y in ((150, 310), (230, 300), (190, 360), (260, 380), (130, 400), (210, 420), (110, 440), (290, 440), (170, 450)):
        r = rnd.uniform(6, 9)
        pts = " ".join(f"{x + (r if i % 2 == 0 else r * 0.45) * math.cos(math.pi / 2 + i * math.pi / 5):.1f},"
                       f"{y - (r if i % 2 == 0 else r * 0.45) * math.sin(math.pi / 2 + i * math.pi / 5):.1f}" for i in range(10))
        stars.append(f'<polygon points="{pts}" fill="#ffd45a" opacity="0.9"/>')
    out.append("".join(stars))
    out.append(path("M150 282 Q200 304 250 282", stroke="#ffd45a", width=4, extra=' opacity="0.8"'))
    for y in (322, 362, 402):
        out.append(circ(200, y, 4.5, "#e9eef8") + circ(199, y - 1, 1.5, "#ffffff"))
    # kulaklar ve baş
    for cx in (140, 260):
        out.append(vol(a, circ(cx, 160, 28), (cx, 160, 28, 28), *c, fur_scale=4))
        out.append(blob(a, cx, 164, 14, 13, "#3a2010", 4, 0.75))
    out.append(vol(a, head_shape(200, 214, 80, 72, jaw=1.1), (200, 214, 80, 72), *c, texture=tex, fur_scale=5))
    out.append(vol(a, ell(200, 252, 40, 30), (200, 252, 40, 30), "#c49a6e", "#8a623e", "#e2c29c", fur_scale=3))
    out.append(eye(a, 168, 210, 11, "#3c2414", pupil=0.6))
    out.append(eye(a, 232, 210, 11, "#3c2414", pupil=0.6))
    out.append(nose(a, 200, 240, 15, 11, "#3c2a24", "#120a08"))
    out.append(mouth(200, 248, "#2e1d14", 12, 9))
    return "".join(out)


def tilki(a: Art, seed=7):
    """Sarı yağmurluklu kızıl tilki yavrusu."""
    c = ("#d9682a", "#8e3510", "#f29a5a")
    coat = ("#f4c430", "#b98712", "#ffe27a")
    tex = strokes(seed, (110, 150, 290, 300), 140, ["#b5501c", "#f6ad74"], length=(4, 8), angle=(60, 120))
    tail = (vol(a, path("M270 450 C340 460 372 410 360 350 C354 322 330 318 322 336 C340 370 320 420 262 430Z"),
                (330, 395, 50, 70), *c, fur_scale=7)
            + vol(a, path("M330 336 C342 318 362 330 360 350 C356 362 344 360 336 352Z"), (346, 340, 16, 18),
                  "#fbf6ee", "#d6cbbd", "#ffffff", fur_scale=4))
    out = [ground(a), sitter(a, coat, "", w=92, top=268, haunch=48, paw=("#3a2a22", "#160d0a", "#5c463c"), leg_w=21, tail=tail)]
    # yağmurluk ayrıntıları: düğmeler, cep, yaka
    out.append(path("M200 296 L200 468", stroke="#b38512", width=3, extra=' opacity="0.7"'))
    for y in (326, 366, 406):
        out.append(circ(212, y, 6, "#6b4a12") + circ(211, y - 2, 2, "#c79a3a"))
    out.append(path("M228 412 h40 v24 h-40Z", fill="none", stroke="#b38512", width=3, extra=' opacity="0.7"'))
    out.append(path("M150 276 L200 310 L250 276 L242 300 L200 330 L158 300Z", fill=a.linear([(0, "#f8d24a"), (1, "#c9971a")])))
    # başlık (kapüşon) arkada
    out.append(vol(a, path("M200 128 C276 128 300 190 296 250 C292 290 268 300 250 296 L150 296 C132 300 108 290 104 250 C100 190 124 128 200 128Z"),
                   (200, 212, 98, 86), *coat, fur=False))
    for cx, side in ((150, -1), (250, 1)):
        out.append(pointed_ear(a, cx, 176, side, c, ("#2a1810", "#4a2a18"), h=60, w=30, tilt=8))
    out.append(vol(a, head_shape(200, 224, 70, 60), (200, 224, 70, 60), *c, texture=tex, fur_scale=4))
    # beyaz yanaklar ve ağız
    out.append(vol(a, path("M132 236 C150 236 176 248 200 284 C224 248 250 236 268 236 C262 270 236 290 200 292 C164 290 138 270 132 236Z"),
                   (200, 262, 68, 30), "#fbf6ee", "#d6cbbd", "#ffffff", fur_scale=4))
    out.append(eye(a, 174, 220, 12, "#c47a18", almond=True, lid=0.15))
    out.append(eye(a, 226, 220, 12, "#c47a18", almond=True, lid=0.15))
    out.append(nose(a, 200, 262, 9, 8, "#3a2a26", "#0e0807"))
    out.append(mouth(200, 268, "#3b2a24", 9, 5))
    out.append(whiskers(186, 270, -1, color="#2a1a12", opacity=0.4, length=44))
    out.append(whiskers(214, 270, 1, color="#2a1a12", opacity=0.4, length=44))
    return "".join(out)


def fil(a: Art, seed=8):
    """Fikri: gri-mavi yavru fil, sarı papatya tacı."""
    c = ("#9fb3c8", "#5d7088", "#cbd8e6")
    tex = path(" ".join(f"M{110 + i * 18} {300 + (i % 3) * 6} q6 4 0 9" for i in range(11)), stroke="#7a8da4", width=1.4,
               extra=' opacity="0.35"')
    out = [ground(a, rx=140)]
    out.append(sitter(a, c, tex, w=100, top=262, haunch=54, legs=(166, 234), leg_w=25,
                      paw=("#d9dfe6", "#a5b0bd", "#f2f5f8")))
    # kulaklar
    for side in (-1, 1):
        x = 200 + side * 96
        ear = (f"M{200 + side * 52} 176 C{x + side * 30} 120 {x + side * 74} 160 {x + side * 66} 236 "
               f"C{x + side * 60} 300 {x + side * 10} 312 {200 + side * 58} 270Z")
        out.append(vol(a, path(ear), (x + side * 22, 220, 52, 70), *c, fur=False, light_pos=(-0.3 * side, -0.4)))
        out.append(vol(a, path(f"M{200 + side * 64} 190 C{x + side * 22} 150 {x + side * 56} 178 {x + side * 52} 234 "
                               f"C{x + side * 48} 280 {x + side * 12} 288 {200 + side * 66} 262Z"),
                       (x + side * 18, 225, 38, 52), "#e7b9bd", "#b98087", "#f6d6d8", fur=False))
    out.append(vol(a, head_shape(200, 206, 74, 70), (200, 206, 74, 70), *c, fur=False))
    # hortum
    trunk = "M182 236 C180 280 178 320 190 352 C198 372 222 372 226 356 C214 352 208 330 212 300 C214 276 218 252 218 236Z"
    out.append(vol(a, path(trunk), (202, 300, 24, 66), *c, fur=False, light_pos=(-0.5, -0.2)))
    for y in range(262, 352, 10):
        out.append(path(f"M{186 + (y - 262) * 0.06} {y} q14 4 26 0", stroke="#6f839b", width=1.4, extra=' opacity="0.5"'))
    for x in (150, 250):
        out.append(path(f"M{x - 14} 180 q14 -8 28 0 M{x - 10} 190 q10 -6 20 0", stroke="#7d90a6", width=1.4,
                        extra=' opacity="0.4"'))
    out.append(eye(a, 168, 204, 10, "#4a3222", lid=0.25))
    out.append(eye(a, 232, 204, 10, "#4a3222", lid=0.25))
    out.append(path("M154 190 Q168 184 180 190 M220 190 Q232 184 246 190", stroke="#2a2420", width=2.2, extra=' opacity="0.7"'))
    out.append(path("M182 266 Q174 278 184 288 M218 266 Q226 278 216 288", stroke="#f6f1e6", width=7))   # küçük dişler
    # papatya tacı
    for i, x in enumerate(range(136, 272, 22)):
        y = 150 - 26 * (1 - ((x - 204) / 70) ** 2)
        petals = "".join(ell(x, y - 9, 4.2, 9, "#ffffff", rot=k, extra=' stroke="#d9d0b4" stroke-width="0.8"')
                         for k in range(0, 360, 30))
        out.append(f'<g transform="rotate({(x - 204) * 0.3} {x} {y})">{petals}'
                   + circ(x, y, 5.5, a.radial([(0, "#ffe35a"), (1, "#e0a10e")])) + '</g>')
    out.append(path("M130 156 Q204 116 278 156", stroke="#6c9b3c", width=3, extra=' opacity="0.8"'))
    return "".join(out)


def penguen(a: Art, seed=9):
    """İmparator penguen yavrusu: pofuduk gri tüy, siyah baş, beyaz yüz maskesi."""
    down = ("#a9a9ad", "#6b6b72", "#d6d6da")
    out = [ground(a, rx=110)]
    body = "M200 196 C268 196 300 280 300 360 C300 440 262 470 200 470 C138 470 100 440 100 360 C100 280 132 196 200 196Z"
    out.append(vol(a, path(body), (200, 333, 100, 137), *down, fur_scale=9,
                   texture=strokes(seed, (100, 200, 300, 470), 300, ["#8c8c92", "#d0d0d4"], length=(6, 11), angle=(60, 120))))
    for side in (-1, 1):
        out.append(vol(a, path(f"M{200 + side * 92} 300 C{200 + side * 124} 340 {200 + side * 126} 400 {200 + side * 112} 428 "
                               f"C{200 + side * 100} 410 {200 + side * 92} 380 {200 + side * 88} 340Z"),
                       (200 + side * 106, 364, 18, 64), *down, fur_scale=6))
    out.append(blob(a, 200, 380, 70, 80, "#e8e8ea", 20, 0.55))
    for x in (170, 230):
        out.append(vol(a, ell(x, 466, 24, 9), (x, 466, 24, 9), "#5a524c", "#2a2420", "#857a70", fur=False))
    # baş: siyah başlık, beyaz maske
    out.append(vol(a, ell(200, 170, 82, 74), (200, 170, 82, 74), "#2a2a2e", "#0c0c0e", "#4a4a52", fur_scale=6))
    out.append(vol(a, path("M200 146 C232 136 270 150 272 186 C274 224 238 246 200 246 C162 246 126 224 128 186 C130 150 168 136 200 146Z"),
                   (200, 192, 72, 52), "#f4f4f2", "#b9b9bc", "#ffffff", fur_scale=4))
    out.append(eye(a, 172, 178, 9, "#2a1e18", pupil=0.6, rim="#060606"))
    out.append(eye(a, 228, 178, 9, "#2a1e18", pupil=0.6, rim="#060606"))
    out.append(path("M188 200 Q200 194 212 200 L200 226Z", fill=a.linear([(0, "#3a3a3e"), (1, "#141416")])))
    out.append(path("M194 204 Q200 201 206 204", stroke="#6a6a70", width=1.5))
    return "".join(out)


def baykus(a: Art, seed=10):
    """Yuvarlak gözlüklü baykuş (kukumav): benekli kahve tüyler."""
    c = ("#9a7650", "#5c4026", "#c6a27a")
    out = [ground(a, rx=100)]
    body = "M200 150 C276 150 300 230 298 320 C296 420 262 466 200 466 C138 466 104 420 102 320 C100 230 124 150 200 150Z"
    feathers = []
    rnd = __import__("random").Random(seed)
    for row in range(10):
        y = 300 + row * 17
        for k in range(-5, 6):
            x = 200 + k * 16 + (8 if row % 2 else 0)
            feathers.append(path(f"M{x - 7} {y} Q{x} {y + 9} {x + 7} {y}", stroke="#6e5034", width=1.6,
                                 extra=f' opacity="{rnd.uniform(0.35, 0.6):.2f}"'))
    breast = "M200 260 C246 260 262 320 258 380 C254 430 232 456 200 456 C168 456 146 430 142 380 C138 320 154 260 200 260Z"
    out.append(vol(a, path(body), (200, 308, 98, 158), *c, fur_scale=5,
                   texture=strokes(seed, (100, 150, 300, 466), 200, ["#7a5a38", "#c7a780"], length=(6, 10))))
    out.append(vol(a, path(breast), (200, 358, 58, 98), "#e3cfae", "#b59a74", "#f6ead4", fur_scale=4,
                   texture="".join(feathers)))
    for side in (-1, 1):
        out.append(vol(a, path(f"M{200 + side * 84} 250 C{200 + side * 118} 300 {200 + side * 118} 390 {200 + side * 96} 440 "
                               f"C{200 + side * 78} 400 {200 + side * 74} 330 {200 + side * 76} 270Z"),
                       (200 + side * 98, 345, 22, 95), "#7e5c3a", "#4a321c", "#a8845e", fur_scale=4))
        for y in (300, 330, 360, 390):
            out.append(path(f"M{200 + side * 86} {y} q{side * 14} 8 {side * 22} 26", stroke="#3c2814", width=1.6,
                            extra=' opacity="0.5"'))
    # kulak tüyleri
    for side in (-1, 1):
        out.append(vol(a, path(f"M{200 + side * 40} 170 L{200 + side * 74} 120 L{200 + side * 82} 176Z"),
                       (200 + side * 64, 150, 20, 30), *c, fur_scale=4))
    # yüz diski ve gözlük
    for side in (-1, 1):
        out.append(vol(a, circ(200 + side * 38, 222, 44), (200 + side * 38, 222, 44, 44), "#e8d5b4", "#b8996e",
                       "#fbf1de", fur_scale=4))
    for side in (-1, 1):
        out.append(eye(a, 200 + side * 38, 222, 17, "#f0a51e", pupil=0.5, lid=0.1))
        out.append(circ(200 + side * 38, 222, 27, "none",
                        f' stroke="{a.linear([(0, "#d9b25a"), (1, "#8a6420")])}" stroke-width="5"'))
        out.append(path(f"M{200 + side * 24} 204 q{side * 8} -6 {side * 18} -4", stroke="#ffffff", width=2,
                        extra=' opacity="0.6"'))
    out.append(path("M189 220 Q200 212 211 220", stroke="#a5781e", width=4))
    out.append(path("M194 236 Q200 232 206 236 L200 256Z", fill=a.linear([(0, "#d8b26a"), (1, "#8a6426")])))
    for x in (176, 192, 208, 224):
        out.append(path(f"M{x - 5} 462 l3 8 M{x} 462 l0 9 M{x + 5} 462 l-3 8", stroke="#c9902a", width=2.4))
    return "".join(out)


def dinozor(a: Art, seed=11):
    """Nane yeşili yavru dinozor: pullu deri, sırt plakaları."""
    c = ("#7fc8a4", "#3e8a66", "#b6e6cc")
    scales = []
    rnd = __import__("random").Random(seed)
    for _ in range(220):
        x, y = rnd.uniform(90, 310), rnd.uniform(150, 470)
        r = rnd.uniform(2.5, 5)
        scales.append(circ(round(x, 1), round(y, 1), round(r, 1), "none",
                           f' stroke="#3f8a66" stroke-width="1" opacity="{rnd.uniform(0.2, 0.4):.2f}"'))
    tex = "".join(scales)
    tail = vol(a, path("M270 440 C330 452 372 440 380 400 C370 420 330 418 290 400Z"), (325, 425, 55, 25), *c,
               fur=False, texture=tex)
    out = [ground(a)]
    plates = "".join(vol(a, path(f"M{x - 13} {y + 12} Q{x - 6} {y - 10} {x} {y - 20} Q{x + 6} {y - 10} {x + 13} {y + 12}Z"),
                         (x, y, 13, 16), "#f2b84b", "#c27f18", "#ffd98a", fur=False)
                     for x, y in ((166, 156), (200, 142), (234, 156), (140, 186), (260, 186), (312, 418), (346, 412)))
    out.append(sitter(a, c, tex, w=88, top=262, haunch=48, paw=("#a8dcc0", "#6aa889", "#d0f0de"), tail=tail))
    out.append(vol(a, path("M200 290 C234 290 248 340 246 390 C244 440 226 462 200 462 C174 462 156 440 154 390 C152 340 166 290 200 290Z"),
                   (200, 376, 46, 86), "#e8efc9", "#b9c48e", "#f7fae6", fur=False,
                   texture=path(" ".join(f"M162 {y} Q200 {y + 6} 238 {y}" for y in range(306, 456, 16)),
                                stroke="#b5bd8a", width=1.6, extra=' opacity="0.7"')))
    out.append(plates)
    out.append(vol(a, head_shape(200, 212, 84, 66, jaw=1.15), (200, 212, 84, 66), *c, fur=False, texture=tex))
    out.append(eye(a, 168, 202, 14, "#c98a24", pupil=0.5, lid=0.1))
    out.append(eye(a, 232, 202, 14, "#c98a24", pupil=0.5, lid=0.1))
    out.append(circ(188, 236, 2.6, "#2f6a4c") + circ(212, 236, 2.6, "#2f6a4c"))
    out.append(path("M162 254 Q200 276 238 254", stroke="#2f6a4c", width=2.4))
    out.append(blob(a, 140, 240, 14, 8, "#f2a6a0", 5, 0.5) + blob(a, 260, 240, 14, 8, "#f2a6a0", 5, 0.5))
    return "".join(out)


def robot(a: Art, seed=12):
    """Küçük robot: fırçalanmış metal gövde, mavi ekran yüz, göğsünde elma biçimli kalp ışığı."""
    metal = lambda: a.linear([(0, "#f4f6f8"), (0.35, "#c9cfd6"), (0.6, "#e6e9ed"), (1, "#8c949e")], 0, 0, 1, 0)
    out = [ground(a, rx=110)]
    # bacaklar ve ayaklar
    for x in (164, 236):
        out.append(f'<rect x="{x - 14}" y="380" width="28" height="70" rx="10" fill="{metal()}"/>')
        out.append(path(f"M{x - 14} 400 h28 M{x - 14} 420 h28", stroke="#7d8590", width=2, extra=' opacity="0.6"'))
        out.append(f'<rect x="{x - 30}" y="444" width="60" height="26" rx="12" fill="{a.linear([(0, "#ff9a3c"), (1, "#c85a10")])}"/>')
    # kollar
    for side in (-1, 1):
        x = 200 + side * 104
        out.append(path(f"M{200 + side * 82} 300 Q{x + side * 14} 320 {x} 380", stroke=metal(), width=22))
        out.append(circ(x, 392, 18, a.radial([(0, "#ffb060"), (1, "#d0601a")])))
        out.append(circ(200 + side * 82, 300, 14, "#6d7681"))
    # gövde
    body = '<rect x="118" y="270" width="164" height="128" rx="30"/>'
    out.append(vol(a, body, (200, 334, 82, 64), "#dfe4e9", "#8f98a3", "#ffffff", fur=False))
    out.append(path("M126 300 h148 M126 372 h148", stroke="#a7afb9", width=1.4, extra=' opacity="0.6"'))
    for x, y in ((132, 284), (268, 284), (132, 384), (268, 384)):
        out.append(circ(x, y, 3.2, "#9aa2ac") + circ(x - 1, y - 1, 1.2, "#ffffff"))
    # elma kalp ışığı
    glow = a.radial([(0, "#ff7a6a", 0.9), (1, "#ff3a2a", 0)], cx="50%", cy="50%", r="50%")
    out.append(circ(200, 338, 52, glow))
    apple = "M200 318 C188 306 164 310 164 334 C164 360 186 378 200 372 C214 378 236 360 236 334 C236 310 212 306 200 318Z"
    out.append(path(apple, fill=a.radial([(0, "#ff8a76"), (0.6, "#e5281c"), (1, "#a3120c")], cx="40%", cy="35%")))
    out.append(path("M200 318 Q202 304 210 298", stroke="#5a3a1a", width=3) + ell(214, 304, 9, 4, "#5aa83a", rot=-25))
    out.append(ell(184, 328, 7, 10, "#ffffff", rot=20, extra=' opacity="0.55"'))
    # boyun ve baş
    out.append(f'<rect x="184" y="246" width="32" height="28" rx="6" fill="{metal()}"/>')
    head = '<rect x="112" y="118" width="176" height="134" rx="40"/>'
    out.append(vol(a, head, (200, 185, 88, 67), "#e9edf1", "#9aa3ad", "#ffffff", fur=False))
    out.append(f'<rect x="132" y="140" width="136" height="90" rx="26" fill="{a.linear([(0, "#1d2c46"), (1, "#0a1222")])}"/>')
    out.append(path("M140 152 Q200 140 260 152", stroke="#ffffff", width=3, extra=' opacity="0.18"'))
    for x in (172, 228):
        out.append(ell(x, 182, 13, 16, a.radial([(0, "#bff3ff"), (0.6, "#46c6ff"), (1, "#1a7fd0")], cx="50%", cy="45%")))
        out.append(blob(a, x, 182, 18, 20, "#46c6ff", 6, 0.45))
        out.append(circ(x + 4, 176, 3.5, "#ffffff"))
    out.append(path("M182 208 Q200 220 218 208", stroke="#7fdcff", width=4))
    # anten ve kulaklar
    out.append(path("M200 118 L200 88", stroke="#8c949e", width=5) + circ(200, 82, 10, a.radial([(0, "#ffd08a"), (1, "#f07a12")])))
    out.append(blob(a, 200, 82, 16, 16, "#ffb347", 5, 0.5))
    for x in (106, 294):
        out.append(f'<rect x="{x - 10}" y="160" width="20" height="50" rx="8" fill="{a.linear([(0, "#ffa24a"), (1, "#c85a10")])}"/>')
    return "".join(out)


HEROES = {
    "tavsan": (tavsan, "Pamuk: mavi örgü atkılı beyaz tavşan"),
    "aslan": (aslan, "Leo: kırmızı papyonlu yavru aslan"),
    "fil": (fil, "Fikri: papatya taçlı yavru fil"),
    "kedi": (kedi, "Beyaz patili turuncu tekir kedi"),
    "kopek": (kopek, "Kırmızı sırt çantalı köpek yavrusu"),
    "ayi": (ayi, "Yıldızlı pijamalı ayı yavrusu"),
    "tilki": (tilki, "Sarı yağmurluklu tilki yavrusu"),
    "penguen": (penguen, "Pofuduk gri penguen yavrusu"),
    "baykus": (baykus, "Yuvarlak gözlüklü baykuş"),
    "dinozor": (dinozor, "Nane yeşili yavru dinozor"),
    "robot": (robot, "Göğsünde elma biçimli kalp ışığı olan küçük robot"),
}


def document(name):
    fn, title = HEROES[name]
    a = Art(prefix=name + "-")
    body = fn(a)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 500" role="img" aria-labelledby="{name}-t">'
            f'<title id="{name}-t">{title}</title><defs>{"".join(a.defs)}</defs>'
            f'<g id="{name}">{body}</g></svg>')


if __name__ == "__main__":
    import os
    import sys
    out = sys.argv[1] if len(sys.argv) > 1 else "svg/heroes"
    only = sys.argv[2:] or list(HEROES)
    os.makedirs(out, exist_ok=True)
    for n in only:
        with open(os.path.join(out, n + ".svg"), "w", encoding="utf-8") as f:
            f.write(document(n))
    print("ok", len(only))
