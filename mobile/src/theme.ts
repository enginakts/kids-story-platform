/**
 * Tasarım belirteçleri — tek kaynak. Renkler uygulama logosundan gelir (mavi gezegen, sarı halka ve yıldız,
 * mercan kitap, lacivert yüz). Bileşenlerde ham renk, rastgele boşluk ya da yazı boyutu kullanılmaz; buradan alınır.
 */
export const colors = {
  background: '#f3f6ff', // logonun açık mavisinden zemin
  surface: '#ffffff',
  surfaceMuted: '#e0e7fb', // kitabın açık mavi sayfası
  ink: '#19214f', // logodaki lacivert (zemin üzerinde 14:1)
  inkMuted: '#4b5380', // ikincil metin (zemin üzerinde ≥ 6.8:1)
  accent: '#2d63da', // logonun koyu mavisi: ana düğmeler (beyaz yazı 5.4:1)
  accentPressed: '#2552b8',
  accentSoft: '#fdc43c', // yıldız ve halka sarısı (lacivert yazı 9.6:1)
  accentTint: '#dbe6ff', // gezegen mavisinin açığı: seçili alanlar, rozetler
  coral: '#ff6f5e', // kitap kenarı: beğeni, sıcak vurgu
  blush: '#ffd6df', // yanak pembesi
  onAccent: '#ffffff', // mavi dolgu üzerindeki yazı
  onInk: '#ffffff', // koyu dolgu üzerindeki yazı
  hairline: '#d6def5',
  border: '#7d86ad', // alan ve seçim çerçevesi (beyaz ve zemin üzerinde ≥ 3:1)
  danger: '#b42318',
  dangerSoft: '#fdecea',
  success: '#1f7a3d',
  successSoft: '#e7f4ec',
  shadow: '#19214f',
  backdrop: 'rgba(25, 33, 79, 0.55)', // pencere arkası
} as const;

/**
 * Okuyucunun gece modu: logonun lacivertinden, karanlık odada göz almayan koyu zemin.
 * Metin zemine göre 15:1, ikincil metin 8:1.
 */
export const night = {
  background: '#121633',
  surface: '#1c2147',
  ink: '#e8ecfb',
  inkMuted: '#a9b0d6',
  hairline: '#2e3563',
} as const;

export const spacing = {
  xxs: 4,
  xs: 8,
  sm: 12,
  md: 16,
  lg: 24,
  xl: 32,
  xxl: 48,
} as const;

export const radius = {
  sm: 10,
  md: 16,
  lg: 24,
  pill: 999,
} as const;

export const type = {
  display: { fontSize: 30, lineHeight: 36, fontWeight: '800' },
  title: { fontSize: 24, lineHeight: 30, fontWeight: '800' },
  heading: { fontSize: 18, lineHeight: 24, fontWeight: '700' },
  body: { fontSize: 16, lineHeight: 24, fontWeight: '400' },
  bodyStrong: { fontSize: 16, lineHeight: 24, fontWeight: '700' },
  label: { fontSize: 14, lineHeight: 20, fontWeight: '600' },
  caption: { fontSize: 13, lineHeight: 18, fontWeight: '400' },
} as const;

/** Dokunma hedefi alt sınırı (Android 48 dp). */
export const touch = { min: 48 } as const;

export const motion = {
  pressIn: 110,
  pressOut: 180,
  enter: 200,
} as const;
