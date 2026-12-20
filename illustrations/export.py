"""SVG kaynaklarından yayındaki WebP dosyalarını üretir (Chrome ile PNG, ardından sıkıştırılmış WebP).

Kullanım: python export.py   (illustrations klasöründen; önce heroes.py ve places.py çalıştırılmış olmalı)
"""
import json
import os
import subprocess
import sys
import tempfile

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
IMG = os.path.join(HERE, "..", "backend", "src", "main", "resources", "static", "img")

# (svg, hedef, genişlik, yükseklik, şeffaf mı)
JOBS = []
for n in os.listdir(os.path.join(HERE, "svg", "heroes")):
    n = n[:-4]
    JOBS.append((f"svg/heroes/{n}.svg", f"heroes/{n}.webp", 600, 750, True))
for n in ("orman", "bulut", "kumsal"):
    JOBS.append((f"svg/places/{n}.svg", f"places/{n}-800.webp", 800, 600, False))
    JOBS.append((f"svg/places/{n}.svg", f"places/{n}-480.webp", 480, 360, False))
for n in ("aile", "sepet", "kapi", "cayir", "paylasma"):
    JOBS.append((f"svg/tales/{n}.svg", f"tales/{n}-900.webp", 900, 1200, False))
    JOBS.append((f"svg/tales/{n}.svg", f"tales/{n}-480.webp", 480, 640, False))


def main():
    tmp = tempfile.mkdtemp()
    render = []
    for i, (svg, _, w, h, _) in enumerate(JOBS):
        render.append([os.path.join(HERE, svg), os.path.join(tmp, f"{i}.png"), w, h])
    jobs = os.path.join(tmp, "jobs.json")
    json.dump(render, open(jobs, "w"))
    subprocess.run(["node", "render.mjs", jobs], cwd=HERE, check=True, shell=sys.platform == "win32")
    total = 0
    for i, (_, out, _, _, alpha) in enumerate(JOBS):
        im = Image.open(os.path.join(tmp, f"{i}.png"))
        im = im.convert("RGBA" if alpha else "RGB")
        dest = os.path.join(IMG, out)
        im.save(dest, "WEBP", quality=72, method=6, alpha_quality=85)
        total += os.path.getsize(dest)
        print(f"{out:28s} {os.path.getsize(dest) / 1024:6.1f} KB")
    print(f"toplam {total / 1024:.0f} KB")


if __name__ == "__main__":
    main()
