"""Gerçekçi vektör çizim araçları: çok duraklı geçişler, bulanık hacim gölgeleri, tüy dokusu ve gerçekçi gözler.

Her şey SVG'dir; tüy kenarları feTurbulence + feDisplacementMap ile, hacim ise kırpılmış (clip) alan içinde
bulanıklaştırılmış gölge/ışık lekeleriyle verilir. Işık sol üstten gelir.
"""
import math
import random

INK = "#1e1712"


class Art:
    def __init__(self, prefix=""):
        self.prefix = prefix
        self.defs = []
        self.n = 0
        self._blur = {}
        self._fur = {}

    def uid(self, k="x"):
        self.n += 1
        return f"{self.prefix}{k}{self.n}"

    def radial(self, stops, cx="40%", cy="35%", r="70%", fx=None, fy=None):
        gid = self.uid("r")
        f = f' fx="{fx}" fy="{fy}"' if fx else ""
        s = "".join(f'<stop offset="{o}" stop-color="{c}"' + (f' stop-opacity="{op}"' if op is not None else "") + "/>"
                    for o, c, *rest in stops for op in [rest[0] if rest else None])
        self.defs.append(f'<radialGradient id="{gid}" cx="{cx}" cy="{cy}" r="{r}"{f}>{s}</radialGradient>')
        return f"url(#{gid})"

    def linear(self, stops, x1=0, y1=0, x2=0, y2=1, units=""):
        gid = self.uid("l")
        s = "".join(f'<stop offset="{o}" stop-color="{c}"' + (f' stop-opacity="{op}"' if op is not None else "") + "/>"
                    for o, c, *rest in stops for op in [rest[0] if rest else None])
        u = ' gradientUnits="userSpaceOnUse"' if units else ""
        self.defs.append(f'<linearGradient id="{gid}" x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}"{u}>{s}</linearGradient>')
        return f"url(#{gid})"

    def blur(self, sd):
        if sd not in self._blur:
            fid = self.uid("b")
            self.defs.append(f'<filter id="{fid}" x="-50%" y="-50%" width="200%" height="200%" color-interpolation-filters="sRGB">'
                             f'<feGaussianBlur stdDeviation="{sd}"/></filter>')
            self._blur[sd] = f"url(#{fid})"
        return self._blur[sd]

    def fur(self, scale=6, freq=0.09, seed=3):
        key = (scale, freq, seed)
        if key not in self._fur:
            fid = self.uid("f")
            self.defs.append(
                f'<filter id="{fid}" x="-8%" y="-8%" width="116%" height="116%" color-interpolation-filters="sRGB">'
                f'<feTurbulence type="fractalNoise" baseFrequency="{freq}" numOctaves="2" seed="{seed}" result="n"/>'
                f'<feDisplacementMap in="SourceGraphic" in2="n" scale="{scale}" xChannelSelector="R" yChannelSelector="G"/>'
                f'</filter>')
            self._fur[key] = f"url(#{fid})"
        return self._fur[key]

    def clip(self, shape):
        cid = self.uid("c")
        self.defs.append(f'<clipPath id="{cid}">{shape}</clipPath>')
        return f"url(#{cid})"


# ---------------------------------------------------------------- temel biçimler

def ell(cx, cy, rx, ry, fill="#000", rot=0, extra=""):
    t = f' transform="rotate({rot} {cx} {cy})"' if rot else ""
    return f'<ellipse cx="{cx}" cy="{cy}" rx="{rx}" ry="{ry}" fill="{fill}"{t}{extra}/>'


def circ(cx, cy, r, fill="#000", extra=""):
    return f'<circle cx="{cx}" cy="{cy}" r="{r}" fill="{fill}"{extra}/>'


def path(d, fill="none", stroke=None, width=0, extra=""):
    s = (f' stroke="{stroke}" stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round"'
         if stroke else "")
    return f'<path d="{d}" fill="{fill}"{s}{extra}/>'


def blob(a, cx, cy, rx, ry, fill, sd, opacity=1.0, rot=0):
    """Bulanık leke: hacim gölgesi ya da ışık için."""
    return ell(cx, cy, rx, ry, fill, rot, f' opacity="{opacity}" filter="{a.blur(sd)}"')


def ground(a, cx=200, cy=470, rx=125, ry=15, opacity=0.32):
    return (blob(a, cx, cy, rx, ry, "#3a2a1a", 8, opacity * 0.6)
            + blob(a, cx, cy - 2, rx * 0.6, ry * 0.55, "#2a1c10", 4, opacity))


def strokes(seed, box, n, colors, length=(7, 14), angle=(80, 100), width=1.2, opacity=0.24, bend=3):
    """Kırpılmış alanın içine kısa tüy çizgileri serper (yöne göre)."""
    rnd = random.Random(seed)
    x0, y0, x1, y1 = box
    out = []
    for _ in range(n):
        x, y = rnd.uniform(x0, x1), rnd.uniform(y0, y1)
        L = rnd.uniform(*length)
        t = math.radians(rnd.uniform(*angle))
        ex, ey = x + L * math.cos(t), y + L * math.sin(t)
        mx, my = (x + ex) / 2 + rnd.uniform(-bend, bend), (y + ey) / 2 + rnd.uniform(-bend, bend)
        c = rnd.choice(colors)
        out.append(f'<path d="M{x:.1f} {y:.1f} Q{mx:.1f} {my:.1f} {ex:.1f} {ey:.1f}" stroke="{c}" '
                   f'stroke-width="{width}" fill="none" stroke-linecap="round" opacity="{opacity}"/>')
    return "".join(out)


def vol(a, shape, box, base, dark, light, *, fur=True, fur_scale=6, texture="", deep=None, rim=None,
        light_pos=(-0.38, -0.42), shade_pos=(0.32, 0.45)):
    """Hacimli parça: `shape` (dolgusuz SVG biçimi) kırpılır; içine taban, gölge, ışık ve doku boyanır.

    box = (cx, cy, rx, ry): parçanın yaklaşık sınırı (gölge/ışık lekelerini yerleştirmek için).
    """
    cx, cy, rx, ry = box
    clip = a.clip(shape)
    sd = max(rx, ry) * 0.28
    inner = [f'<rect x="{cx - rx * 1.5}" y="{cy - ry * 1.5}" width="{rx * 3}" height="{ry * 3}" fill="{base}"/>',
             blob(a, cx + rx * shade_pos[0], cy + ry * shade_pos[1], rx * 0.95, ry * 0.8, dark, sd, 0.85)]
    if deep:
        inner.append(blob(a, cx + rx * (shade_pos[0] + 0.25), cy + ry * (shade_pos[1] + 0.35), rx * 0.6, ry * 0.45,
                          deep, sd * 0.7, 0.7))
    inner.append(blob(a, cx + rx * light_pos[0], cy + ry * light_pos[1], rx * 0.6, ry * 0.5, light, sd * 0.9, 0.9))
    if rim:
        inner.append(blob(a, cx - rx * 0.95, cy, rx * 0.18, ry * 0.85, rim, sd * 0.35, 0.55))
    inner.append(texture)
    f = f' filter="{a.fur(fur_scale)}"' if fur else ""
    return f'<g{f}><g clip-path="{clip}">{"".join(inner)}</g></g>'


def eye(a, cx, cy, r, iris, *, almond=False, lid=0.0, look=(0.0, 0.0), pupil=0.45, slit=False, rim="#14100c"):
    """Gerçekçi göz: koyu çerçeve, geçişli iris, gözbebeği, iki parlama, üst kapak gölgesi."""
    ry = r * (0.82 if almond else 1.0)
    lx, ly = cx + look[0] * r * 0.15, cy + look[1] * r * 0.15
    ir = a.radial([(0, "#ffffff", 0.0), (0.25, iris), (0.8, _mix(iris, "#000000", 0.45)), (1, "#0d0906")],
                  cx="50%", cy="50%", r="50%")
    clip = a.clip(ell(cx, cy, r, ry))
    if slit:
        pup = ell(lx, ly, r * 0.18, ry * 0.8, "#060403")
    else:
        pup = circ(lx, ly, r * pupil, "#060403")
    inner = (circ(lx, ly, r * 1.02, ir) + pup
             + blob(a, cx, cy - ry * (0.95 - lid), r * 1.2, ry * 0.55, "#000000", r * 0.22, 0.55))
    return (ell(cx, cy, r + 2.2, ry + 2.2, rim)
            + f'<g clip-path="{clip}">{inner}</g>'
            + ell(lx + r * 0.32, ly - ry * 0.36, r * 0.24, r * 0.2, "#ffffff", extra=' opacity="0.95"')
            + circ(lx - r * 0.3, ly + ry * 0.4, r * 0.09, "#ffffff", ' opacity="0.7"'))


def whiskers(cx, cy, side, n=3, length=70, color="#ffffff", opacity=0.75, spread=10, droop=6):
    out = []
    for i in range(n):
        y = cy + (i - (n - 1) / 2) * spread * 0.6
        ex, ey = cx + side * length, y + (i - (n - 1) / 2) * spread + droop
        out.append(path(f"M{cx} {y} Q{cx + side * length * 0.5} {y - 3} {ex} {ey}", stroke=color, width=1.3,
                        extra=f' opacity="{opacity}"'))
    return "".join(out)


def knit(box, color, seed=1, opacity=0.45, step=9):
    """Örgü dokusu: sıra sıra küçük V'ler."""
    x0, y0, x1, y1 = box
    out = []
    y = y0
    row = 0
    while y < y1:
        x = x0 + (step / 2 if row % 2 else 0)
        while x < x1:
            out.append(f"M{x:.1f} {y:.1f} L{x + step / 2:.1f} {y + step * 0.7:.1f} L{x + step:.1f} {y:.1f}")
            x += step
        y += step * 0.75
        row += 1
    return path(" ".join(out), stroke=color, width=1.6, extra=f' opacity="{opacity}"')


def _mix(c1, c2, t):
    a = [int(c1[i:i + 2], 16) for i in (1, 3, 5)]
    b = [int(c2[i:i + 2], 16) for i in (1, 3, 5)]
    return "#" + "".join(f"{round(x + (y - x) * t):02x}" for x, y in zip(a, b))


mix = _mix
