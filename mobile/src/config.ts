import { Platform } from 'react-native';

/**
 * Backend adresi.
 * - Web önizlemesi: göreli adres; webpack `/api` isteklerini localhost:8080'e aktarır.
 * - Android emülatörü: 10.0.2.2 bilgisayarın kendisidir.
 * - Gerçek telefon: bilgisayarın yerel ağ IP'si yazılmalı (ör. http://192.168.1.20:8080).
 */
export const API_BASE_URL = Platform.select({
  web: '',
  android: 'http://10.0.2.2:8080',
  default: 'http://localhost:8080',
});

/** Web sitesinin adresi (tarayıcıda açılan sayfalar, ör. KVKK aydınlatma metni). */
export const WEB_BASE_URL = API_BASE_URL || 'http://localhost:8080';
