import { Platform } from 'react-native';

/**
 * Yayındaki backend adresi (HTTPS zorunlu; Android yayın sürümü şifresiz http'ye izin vermez).
 * Play Store derlemesinden önce üretim alan adı buraya yazılmalı, ör. 'https://api.ornek.com'.
 */
export const PRODUCTION_URL = '';

/**
 * Geliştirmedeki backend adresi.
 * - Web önizlemesi: göreli adres; webpack `/api` isteklerini localhost:8080'e aktarır.
 * - Android emülatörü: 10.0.2.2 bilgisayarın kendisidir.
 * - Gerçek telefon: bilgisayarın yerel ağ IP'si yazılmalı (ör. http://192.168.1.20:8080).
 */
const DEVELOPMENT_URL = Platform.select({
  web: '',
  android: 'http://10.0.2.2:8080',
  default: 'http://localhost:8080',
});

if (!__DEV__ && !PRODUCTION_URL.startsWith('https://')) {
  // Yanlış derleme sessizce boş ekranla yayına çıkmasın: kapalı testte ilk açılışta görülür.
  throw new Error(
    'src/config.ts: PRODUCTION_URL https:// ile başlayan üretim adresi olmalı.',
  );
}

export const API_BASE_URL = __DEV__ ? DEVELOPMENT_URL : PRODUCTION_URL;

/** Web sitesinin adresi (tarayıcıda açılan sayfalar, ör. KVKK aydınlatma metni). */
export const WEB_BASE_URL = API_BASE_URL || 'http://localhost:8080';
