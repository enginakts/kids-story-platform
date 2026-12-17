import { api, startSession, type AuthResponse } from './client';

/** Backend: AccountResponse. */
export type Account = {
  firstName: string;
  lastName: string;
  email: string;
  emailVerified: boolean;
  memberSince: string;
  children: number;
  stories: number;
  storyCredits: number;
  interactiveCredits: number;
};

export const getAccount = () => api<Account>('/api/v1/account');
export const resendVerification = () =>
  api<void>('/api/v1/account/verify-email/resend', { method: 'POST' });

export const ACCOUNT_NAME_MAX = 100;

export const updateName = (firstName: string, lastName: string) =>
  api<Account>('/api/v1/account/name', {
    method: 'PUT',
    body: { firstName, lastName },
  });

/** Bütün mobil oturumlar kapanır; yanıttaki yeni belirteçlerle bu cihaz oturumda kalır. */
export async function changePassword(
  currentPassword: string,
  newPassword: string,
) {
  await startSession(
    await api<AuthResponse>('/api/v1/account/password', {
      method: 'POST',
      body: { currentPassword, newPassword },
    }),
  );
}

/** KVKK: hesap, çocuk ve masal metinleri (resim ve ses yok). */
export const exportAccount = () => api<unknown>('/api/v1/account/export');

/** Hesabı kalıcı olarak siler; confirmWord "SİL" olmalıdır. */
export const deleteAccount = (confirmWord: string, password: string) =>
  api<void>('/api/v1/account/delete', {
    method: 'POST',
    body: { confirmWord, password },
  });
