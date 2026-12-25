import { api } from './client';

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
  /** Uygulamada kredi satın alma açık mı (sunucu ayarı). */
  purchasesAvailable: boolean;
  /** Gösterilecek paket var mı; satış açılmadan önce "Yakında" olarak görünürler. */
  packagesVisible: boolean;
  /** Geçerli planın bitiş günü ("24 Mart 2027"); plan yoksa null. */
  planUntil: string | null;
  /** Plan bitmek üzereyse gösterilecek uyarı. */
  planNotice: string | null;
  /** Keşfet'te reklam gösterilir mi; yalnızca Gelişmiş Paket'te gösterilmez. */
  discoverAds: boolean;
  /** false: hesap Google ile açıldı, kendi parolası yok. */
  hasPassword: boolean;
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

/** Bu telefon dahil bütün oturumlar kapanır; yeni parolayla yeniden giriş yapılır. */
export const changePassword = (currentPassword: string, newPassword: string) =>
  api<void>('/api/v1/account/password', {
    method: 'POST',
    body: { currentPassword, newPassword },
  });

/** Ödeme ve fatura için telefon ve adres. */
export type BillingContact = { phone: string; city: string; address: string };

export const CITY_MAX = 50;
export const ADDRESS_MAX = 300;

const CONTACT = '/api/v1/account/billing-contact';
/** Kayıt yoksa undefined döner. */
export const getBillingContact = () => api<BillingContact | undefined>(CONTACT);
export const saveBillingContact = (contact: BillingContact) =>
  api<BillingContact>(CONTACT, { method: 'PUT', body: contact });
export const deleteBillingContact = () =>
  api<void>(CONTACT, { method: 'DELETE' });

/** KVKK: hesap, iletişim, sipariş, çocuk ve masal metinleri (resim ve ses yok). */
export const exportAccount = () => api<unknown>('/api/v1/account/export');

/** Hesabı kalıcı olarak siler; confirmWord "SİL" olmalıdır. */
export const deleteAccount = (confirmWord: string, password: string) =>
  api<void>('/api/v1/account/delete', {
    method: 'POST',
    body: { confirmWord, password },
  });
