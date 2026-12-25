import { Linking } from 'react-native';
import { api, type AuthResponse } from './client';

/** Tarayıcıdaki girişten sonra uygulamaya dönüş adresi (AndroidManifest.xml'de tanımlı). */
const RETURN_URL = 'masaldunyasi://giris';

export const googleEnabled = () =>
  api<{ enabled: boolean }>('/api/v1/auth/google', { auth: false }).then(
    r => r.enabled,
  );

/** Google sayfasını telefonun tarayıcısında açar; dönen gizli değer sonucu alırken geri gönderilir. */
export async function openGoogle(): Promise<string> {
  const { url, secret } = await api<{ url: string; secret: string }>(
    '/api/v1/auth/google/start',
    { method: 'POST', auth: false },
  );
  await Linking.openURL(url);
  return secret;
}

/** Dönüş bağlantısındaki kod; giriş yarıda kaldıysa ya da bağlantı başka bir şeyse null. */
export const googleCode = (url: string) =>
  url.startsWith(RETURN_URL)
    ? /[?&]code=([\w-]+)/.exec(url)?.[1] ?? null
    : null;

export const finishGoogle = (code: string, secret: string) =>
  api<AuthResponse>('/api/v1/auth/google/finish', {
    method: 'POST',
    body: { code, secret },
    auth: false,
  });
