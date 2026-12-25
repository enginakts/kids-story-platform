import { API_BASE_URL, API_NOT_CONFIGURED } from '../config';
import { clearTokens, loadTokens, saveTokens, type Tokens } from './tokenStore';

/**
 * Backend istemcisi. Her isteğe erişim belirtecini ekler; süresi dolmuşsa (ya da 401 gelirse)
 * yenileme belirteciyle bir kez yeniler. Oturum yalnızca sunucu yenilemeyi reddederse kapatılır;
 * bağlantı sorunu ya da geçici sunucu hatası oturumu düşürmez.
 */

export type AuthResponse = {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  refreshToken: string;
};

/** Backend'in ProblemDetail yanıtı: `detail` genel mesaj, `errors` alan bazlı mesajlar. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly fieldErrors: Record<string, string> = {},
    /** Plan sınırı (PLAN_LIMIT) ya da biten kredi (NO_CREDITS) krediler ekranına yönlendirir; PLAN_REQUIRED Keşfet'i kilitler. */
    readonly code?: string,
  ) {
    super(message);
  }
}

/** Ekranda gösterilecek mesaj: API hatasıysa sunucunun mesajı, değilse genel mesaj. */
export function errorMessage(e: unknown): string {
  return e instanceof ApiError
    ? e.message
    : 'Bir şeyler ters gitti. Lütfen tekrar deneyin.';
}

/** Ebeveynin planı yetmedi: paket seçilebilen krediler ekranı açılmalı. */
export const needsPlan = (e: unknown): e is ApiError =>
  e instanceof ApiError && (e.code === 'PLAN_LIMIT' || e.code === 'NO_CREDITS');

type RefreshResult = 'ok' | 'rejected' | 'unreachable';

/** Yanıt vermeyen sunucuda ekran sonsuza dek beklemesin. */
const TIMEOUT_MS = 45_000;

const unreachable = () =>
  new ApiError(0, 'Sunucuya ulaşılamadı. İnternet bağlantınızı kontrol edin.');

/** İsteği gönderip gövdeyi okur; bağlantı kopar ya da süre dolarsa reddeder. */
async function request(url: string, init: RequestInit) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), TIMEOUT_MS);
  try {
    const res = await fetch(url, { ...init, signal: controller.signal });
    return { ok: res.ok, status: res.status, text: await res.text() };
  } finally {
    clearTimeout(timer);
  }
}

let tokens: Tokens | null = null;
let refreshing: Promise<RefreshResult> | null = null;
let onSignedOut: (() => void) | null = null;

/** Oturum düştüğünde (yenileme başarısız) çağrılır. */
export function setSignedOutHandler(handler: (() => void) | null) {
  onSignedOut = handler;
}

export async function restoreSession(): Promise<boolean> {
  tokens = await loadTokens();
  return tokens != null;
}

export async function startSession(auth: AuthResponse) {
  tokens = {
    accessToken: auth.accessToken,
    refreshToken: auth.refreshToken,
    expiresAt: Date.now() + auth.expiresIn * 1000,
  };
  await saveTokens(tokens);
}

export async function endSession() {
  const refreshToken = tokens?.refreshToken;
  tokens = null;
  await clearTokens();
  if (refreshToken) {
    // Sunucudaki yenileme belirtecini de iptal et; başarısız olsa bile yerel oturum kapanmıştır.
    fetch(`${API_BASE_URL}/api/v1/auth/logout`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken }),
    }).catch(() => {});
  }
}

async function refresh(): Promise<RefreshResult> {
  if (!tokens) return 'rejected';
  if (!refreshing) {
    const refreshToken = tokens.refreshToken;
    refreshing = (async () => {
      try {
        const res = await request(`${API_BASE_URL}/api/v1/auth/refresh`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ refreshToken }),
        });
        if (!res.ok)
          return [400, 401, 403].includes(res.status)
            ? 'rejected'
            : 'unreachable';
        // beklerken çıkış yapıldıysa eski oturumu geri getirme
        if (tokens?.refreshToken !== refreshToken) return 'unreachable';
        await startSession(JSON.parse(res.text) as AuthResponse);
        return 'ok';
      } catch {
        return 'unreachable';
      } finally {
        refreshing = null;
      }
    })();
  }
  return refreshing;
}

function toError(status: number, text: string): ApiError {
  let message = 'Bir şeyler ters gitti. Lütfen tekrar deneyin.';
  let fieldErrors: Record<string, string> = {};
  let code: string | undefined;
  try {
    const body = JSON.parse(text);
    if (typeof body?.detail === 'string' && body.detail) message = body.detail;
    if (body?.errors && typeof body.errors === 'object')
      fieldErrors = body.errors;
    if (typeof body?.code === 'string') code = body.code;
  } catch {
    // gövde JSON değil
  }
  return new ApiError(status, message, fieldErrors, code);
}

/** api() dışındaki istekler (sahne resmi ve sesi) için güncel oturum başlığı. */
export async function authHeaders(): Promise<Record<string, string>> {
  if (tokens && tokens.expiresAt - Date.now() < 30_000) await refresh();
  return tokens ? { Authorization: `Bearer ${tokens.accessToken}` } : {};
}

type Options = { method?: string; body?: unknown; auth?: boolean };

export async function api<T>(
  path: string,
  { method = 'GET', body, auth = true }: Options = {},
): Promise<T> {
  if (API_NOT_CONFIGURED) {
    throw new ApiError(0, 'Sunucu adresi tanımlanmamış (yayın derlemesi).');
  }
  const send = async () => {
    const headers: Record<string, string> = { Accept: 'application/json' };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (auth && tokens) headers.Authorization = `Bearer ${tokens.accessToken}`;
    try {
      return await request(`${API_BASE_URL}${path}`, {
        method,
        headers,
        body: body === undefined ? undefined : JSON.stringify(body),
      });
    } catch {
      throw unreachable();
    }
  };

  if (auth && tokens && tokens.expiresAt - Date.now() < 30_000) {
    await refresh();
  }

  let res = await send();

  if (res.status === 401 && auth && tokens) {
    const result = await refresh();
    if (result === 'unreachable') throw unreachable();
    if (result === 'ok') {
      res = await send();
    } else {
      await endSession();
      onSignedOut?.();
      throw new ApiError(
        401,
        'Oturumunuzun süresi doldu. Lütfen tekrar giriş yapın.',
      );
    }
  }

  if (!res.ok) throw toError(res.status, res.text);
  // Gövdesiz yanıtlarda (204, bazı 202) undefined döner; POST /stories 202 ile masal özetini döndürür.
  return (res.text ? JSON.parse(res.text) : undefined) as T;
}
