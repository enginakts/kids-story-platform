import { Platform } from 'react-native';

/**
 * Geliştirmede telefon/emülatör backend'e nasıl ulaşır:
 * - Varsayılan (USB ya da emülatör): `npm run android:reverse` telefonun localhost:8080'ini bilgisayara
 *   aktarır. Backend'in kurduğu adresler (ödeme dönüşü, KVKK) de localhost:8080 olduğu için telefon
 *   tarayıcısında da aynen açılır.
 * - Kablosuz deneme: bilgisayarın yerel ağ adresini yazın (ör. 'http://192.168.1.20:8080').
 *   Bu durumda backend'in APP_BASE_URL değeri de aynı adres olmalıdır.
 */
const DEV_LAN_URL = '';

/**
 * Yayın derlemesinin konuşacağı sunucu. Yayında şifresiz http kapalıdır; adres https olmalıdır.
 * Henüz sunucu yok: boşken yayın derlemesi istek atmaz, açık bir hata verir (bkz. client.ts).
 */
const RELEASE_API_URL = '';

function resolveApiBaseUrl(): string {
  if (Platform.OS === 'web') {
    return ''; // webpack /api isteklerini localhost:8080'e aktarır
  }
  if (!__DEV__) {
    return RELEASE_API_URL;
  }
  return DEV_LAN_URL || 'http://localhost:8080';
}

export const API_BASE_URL = resolveApiBaseUrl();

/** Yayın derlemesinde sunucu adresi tanımlanmamışsa true. */
export const API_NOT_CONFIGURED = Platform.OS !== 'web' && API_BASE_URL === '';

/** Web sitesinin adresi (tarayıcıda açılan sayfalar, ör. KVKK aydınlatma metni). */
export const WEB_BASE_URL = API_BASE_URL || 'http://localhost:8080';
