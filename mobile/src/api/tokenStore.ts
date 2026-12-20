import * as Keychain from 'react-native-keychain';

/** Telefonda belirteçler cihazın güvenli deposunda (Android Keystore / iOS Keychain) tutulur. */

export type Tokens = {
  accessToken: string;
  refreshToken: string;
  expiresAt: number;
};

const SERVICE = 'masal-dunyasi.auth';

export async function loadTokens(): Promise<Tokens | null> {
  const entry = await Keychain.getGenericPassword({ service: SERVICE });
  if (!entry) return null;
  try {
    return JSON.parse(entry.password) as Tokens;
  } catch {
    return null;
  }
}

export async function saveTokens(tokens: Tokens): Promise<void> {
  await Keychain.setGenericPassword('session', JSON.stringify(tokens), {
    service: SERVICE,
  });
}

export async function clearTokens(): Promise<void> {
  await Keychain.resetGenericPassword({ service: SERVICE });
}
