import { API_BASE_URL } from '../config';
import { clearTokens, loadTokens, saveTokens, type Tokens } from './tokenStore';

/**
 * Backend istemcisi. Her isteğe erişim belirtecini ekler; süresi dolmuşsa (ya da 401 gelirse)
 * yenileme belirteciyle bir kez yeniler. Yenileme de başarısızsa oturum kapatılır.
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

let tokens: Tokens | null = null;
let refreshing: Promise<boolean> | null = null;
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

async function refresh(): Promise<boolean> {
  if (!tokens) return false;
  if (!refreshing) {
    const refreshToken = tokens.refreshToken;
    refreshing = (async () => {
      try {
        const res = await fetch(`${API_BASE_URL}/api/v1/auth/refresh`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ refreshToken }),
        });
        if (!res.ok) return false;
        await startSession((await res.json()) as AuthResponse);
        return true;
      } catch {
        return false;
      } finally {
        refreshing = null;
      }
    })();
  }
  return refreshing;
}

async function toError(res: Response): Promise<ApiError> {
  let message = 'Bir şeyler ters gitti. Lütfen tekrar deneyin.';
  let fieldErrors: Record<string, string> = {};
  try {
    const body = await res.json();
    if (typeof body?.detail === 'string' && body.detail) message = body.detail;
    if (body?.errors && typeof body.errors === 'object')
      fieldErrors = body.errors;
  } catch {
    // gövde JSON değil
  }
  return new ApiError(res.status, message, fieldErrors);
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
  const send = () => {
    const headers: Record<string, string> = { Accept: 'application/json' };
    if (body !== undefined) headers['Content-Type'] = 'application/json';
    if (auth && tokens) headers.Authorization = `Bearer ${tokens.accessToken}`;
    return fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  };

  if (auth && tokens && tokens.expiresAt - Date.now() < 30_000) {
    await refresh();
  }

  let res: Response;
  try {
    res = await send();
  } catch {
    throw new ApiError(
      0,
      'Sunucuya ulaşılamadı. İnternet bağlantınızı kontrol edin.',
    );
  }

  if (res.status === 401 && auth && tokens) {
    if (await refresh()) {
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

  if (!res.ok) throw await toError(res);
  // Gövdesiz yanıtlarda (204, bazı 202) undefined döner; POST /stories 202 ile masal özetini döndürür.
  const text = await res.text();
  return (text ? JSON.parse(text) : undefined) as T;
}
