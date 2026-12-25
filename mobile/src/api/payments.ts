import { api } from './client';

/** Backend: PaymentResponses. Tutarlar sunucudan gösterilecek biçimde gelir. */
export type CreditPackage = {
  code: string;
  name: string;
  storyCredits: number;
  price: string;
  pricePerCredit: string;
  savings: string | null;
  listPrice: string | null;
  badge: string | null;
  /** Bu paketi alan hesabın ekleyebileceği en çok çocuk profili. */
  maxChildProfiles?: number;
  /** Satın alma gününden itibaren geçerlilik. */
  validityMonths: number;
  /** Keşfet bu pakette reklamsızdır. */
  adFree: boolean;
};

export type Order = {
  orderNo: string;
  status: 'PENDING' | 'PAID' | 'FAILED' | 'EXPIRED' | 'REFUNDED';
  statusLabel: string;
  packageName: string;
  storyCredits: number;
  amount: string;
  createdAt: string;
};

const PAYMENTS = '/api/v1/payments';

/** available false ise bu uygulamada satın alma kapalıdır; paketler geldiyse "Yakında" olarak gösterilir. */
export const getPackages = () =>
  api<{ available: boolean; packages: CreditPackage[] }>(
    `${PAYMENTS}/packages`,
  );
export const listOrders = () => api<Order[]>(`${PAYMENTS}/orders`);
export const getOrder = (orderNo: string) =>
  api<Order>(`${PAYMENTS}/orders/${orderNo}`);

/** Siparişi açar; ödeme, dönen adreste iyzico'nun sayfasında yapılır. */
export const createOrder = (packageCode: string) =>
  api<{ orderNo: string; paymentPageUrl: string }>(`${PAYMENTS}/orders`, {
    method: 'POST',
    body: { packageCode },
  });
