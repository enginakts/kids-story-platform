"""Gözden geçirme için yan yana dizilmiş önizleme (renkli zeminler üzerinde). python sheet.py out.jpg bg1,bg2 a.png b.png ..."""
import sys
from PIL import Image
out, bgs, files = sys.argv[1], sys.argv[2].split(','), sys.argv[3:]
ims = [Image.open(f).convert('RGBA') for f in files]
w = max(i.width for i in ims); h = max(i.height for i in ims); cols = min(6, len(ims)); rows = (len(ims) + cols - 1) // cols
sheet = Image.new('RGB', (cols * (w + 8), rows * (h + 8)), '#777')
for k, im in enumerate(ims):
    bg = Image.new('RGBA', im.size, bgs[k % len(bgs)]); bg.alpha_composite(im)
    sheet.paste(bg.convert('RGB'), ((k % cols) * (w + 8), (k // cols) * (h + 8)))
sheet.save(out, quality=85)
