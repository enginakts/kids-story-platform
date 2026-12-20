/** Yalnızca masaüstü önizlemesi: tarayıcıda güvenli depo olmadığı için localStorage kullanılır. */

export type Tokens = {
  accessToken: string;
  refreshToken: string;
  expiresAt: number;
};

const KEY = 'masal-dunyasi.auth';

// Bu dosya yalnızca tarayıcıda derlenir; projenin TypeScript ayarı DOM türlerini içermediği için en küçük tanım.
type WebStorage = {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
  removeItem(key: string): void;
};
const storage = (globalThis as unknown as { localStorage: WebStorage })
  .localStorage;

export async function loadTokens(): Promise<Tokens | null> {
  const raw = storage.getItem(KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as Tokens;
  } catch {
    return null;
  }
}

export async function saveTokens(tokens: Tokens): Promise<void> {
  storage.setItem(KEY, JSON.stringify(tokens));
}

export async function clearTokens(): Promise<void> {
  storage.removeItem(KEY);
}
