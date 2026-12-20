# Masal Dünyası çizimleri

Web ve mobilde kullanılan kahraman, mekân ve ana sayfa resimleri burada, kodla yazılmış SVG olarak tutulur.
Üslup: gerçekçi vektör sanatı. Doğal oranlar, sol üstten gelen ışıkla katmanlı ışık-gölge, tüy dokusu
(feTurbulence + feDisplacementMap), gerçekçi gözler (geçişli iris, parlama, kapak gölgesi); manzaralarda hava
perspektifi (uzak katmanlar açık, mavimsi ve bulanık).

- `kit.py`: ortak çizim araçları (hacimli parça `vol`, göz, bıyık, tüy çizgileri, örgü dokusu, geçişler, filtreler).
- `heroes.py`: 11 kahraman (400×500, şeffaf zemin, oturur poz).
- `places.py`: 3 mekân (800×600) ve ana sayfadaki 5 sahne (600×800); sahneler kahramanları yeniden kullanır.
- `export.py`: SVG'leri Chrome ile çizip sıkıştırılmış WebP olarak `backend/.../static/img` altına yazar.
- `scene.json`: ortak çizim dili.

## Yeniden üretme

```sh
cd illustrations
python heroes.py svg/heroes
python places.py svg
python export.py      # kahraman 600×750, mekân 800/480, sahne 900/480 genişlik; WebP kalite 72
```

SVG denetimi ve çizim akışı için `.claude/skills/vector-illustration` ve `illustration-plan` skill'leri kullanıldı.
