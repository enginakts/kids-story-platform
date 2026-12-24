/**
 * Tasarım belirteçleri — tek kaynak. Renkler web sitesinin kimliğinden gelir.
 * Bileşenlerde ham renk, rastgele boşluk ya da yazı boyutu kullanılmaz; buradan alınır.
 */
export const colors = {
  background: '#f2f0e4', // web zemini
  surface: '#ffffff',
  surfaceMuted: '#e6e3d4',
  ink: '#0e0d0d',
  inkMuted: '#5c584c', // ikincil metin (zemin üzerinde ≥ 6:1)
  accent: '#f24405',
  accentPressed: '#e24004',
  accentSoft: '#ff8c00',
  onAccent: '#0e0d0d',
  onInk: '#ffffff', // koyu dolgu üzerindeki yazı
  hairline: '#dcd8c6',
  border: '#8a8571', // alan ve seçim çerçevesi (beyaz ve zemin üzerinde ≥ 3:1)
  danger: '#b42318',
  dangerSoft: '#fdecea',
  success: '#1f7a3d',
  successSoft: '#e7f4ec',
  shadow: '#0e0d0d',
  backdrop: 'rgba(14, 13, 13, 0.55)', // pencere arkası
} as const;

/**
 * Okuyucunun gece modu: karanlık odada göz almayan, sıcak tonlu koyu zemin.
 * Metin zemine göre ≥ 12:1, ikincil metin ≥ 7:1.
 */
export const night = {
  background: '#14131a',
  surface: '#1f1d26',
  ink: '#ece6d6',
  inkMuted: '#aaa396',
  hairline: '#34313d',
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
