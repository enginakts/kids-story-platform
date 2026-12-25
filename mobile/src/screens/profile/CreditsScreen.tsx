import { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  AppState,
  Linking,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { useFocusEffect } from '@react-navigation/native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { CloudOff } from 'lucide-react-native';
import { getAccount, getBillingContact, type Account } from '../../api/account';
import { errorMessage } from '../../api/client';
import {
  createOrder,
  getOrder,
  getPackages,
  listOrders,
  type CreditPackage,
  type Order,
} from '../../api/payments';
import Button from '../../components/Button';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import type { RootStackParamList } from '../../navigation/types';
import { colors, radius, spacing, type } from '../../theme';

type Props = NativeStackScreenProps<RootStackParamList, 'Credits'>;

type Data = {
  available: boolean;
  packages: CreditPackage[];
  account: Account;
  hasContact: boolean;
  orders: Order[];
};
type Waiting = { orderNo: string; url: string };

const POLL_MS = 4000;

const orderDate = (iso: string) =>
  new Date(iso).toLocaleDateString('tr-TR', {
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });

/**
 * Kredi paketleri. Ödeme telefonun tarayıcısında, iyzico'nun sayfasında yapılır; kart bilgisi uygulamaya hiç girmez.
 * Sonuç her zaman sunucudan sorulur, tarayıcıdan dönmek ödeme yapıldığı anlamına gelmez.
 */
export default function CreditsScreen({ navigation, route }: Props) {
  const [data, setData] = useState<Data | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [refreshing, setRefreshing] = useState(false);
  const [buying, setBuying] = useState<string | null>(null);
  const [waiting, setWaiting] = useState<Waiting | null>(null);
  const [paid, setPaid] = useState<Order | null>(null);
  const [error, setError] = useState<string | null>(null);
  const sending = useRef(false); // çift dokunuş iki sipariş açmasın

  const load = useCallback(async () => {
    try {
      const [sale, account, contact, orders] = await Promise.all([
        getPackages(),
        getAccount(),
        getBillingContact(),
        listOrders(),
      ]);
      setData({ ...sale, account, hasContact: !!contact, orders });
      setLoadError(null);
    } catch (e) {
      setLoadError(errorMessage(e));
    }
  }, []);

  useFocusEffect(
    useCallback(() => {
      load();
    }, [load]),
  );

  const refresh = async () => {
    setRefreshing(true);
    await load();
    setRefreshing(false);
  };

  const orderNo = waiting?.orderNo;
  useEffect(() => {
    if (!orderNo) return;
    let active = true;
    let checking = false;
    const check = async () => {
      if (checking) return;
      checking = true;
      try {
        const order = await getOrder(orderNo);
        if (!active || order.status === 'PENDING') return;
        setWaiting(null);
        if (order.status === 'PAID') setPaid(order);
        else setError('Ödeme tamamlanmadı, kredi yüklenmedi.');
        await load();
      } catch {
        // Bağlantı gelince yeniden denenir
      } finally {
        checking = false;
      }
    };
    const timer = setInterval(check, POLL_MS);
    const sub = AppState.addEventListener('change', state => {
      if (state === 'active') check();
    });
    return () => {
      active = false;
      clearInterval(timer);
      sub.remove();
    };
  }, [orderNo, load]);

  const openPage = (url: string) =>
    Linking.openURL(url).catch(() => setError('Ödeme sayfası açılamadı.'));

  const buy = async (code: string) => {
    if (sending.current) return;
    sending.current = true;
    setBuying(code);
    setError(null);
    setPaid(null);
    try {
      const order = await createOrder(code);
      setWaiting({ orderNo: order.orderNo, url: order.paymentPageUrl });
      await openPage(order.paymentPageUrl);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      sending.current = false;
      setBuying(null);
    }
  };

  const canBuy = !!data?.account.emailVerified && data.hasContact;

  return (
    <Screen onRefresh={refresh} refreshing={refreshing}>
      <ScreenHeader
        title="Krediler"
        subtitle={
          data
            ? `Her masal 1 kredidir. Kalan masal krediniz: ${data.account.storyCredits}`
            : 'Her masal 1 kredidir.'
        }
        onBack={() => navigation.goBack()}
      />
      {data ? (
        <View style={styles.sections}>
          <FormError message={error ?? loadError} />
          {data.account.planUntil ? (
            <Text style={styles.text}>
              {data.account.planNotice ??
                `Planınız ${data.account.planUntil} gününe kadar geçerli.`}
            </Text>
          ) : null}
          {route.params?.notice && !paid ? (
            <Text style={styles.text} accessibilityRole="alert">
              {route.params.notice}
            </Text>
          ) : null}
          {paid ? (
            <View
              style={styles.success}
              accessibilityRole="alert"
              accessibilityLiveRegion="polite"
            >
              <Text style={styles.name}>Ödeme alındı</Text>
              <Text style={styles.text}>
                {`+${paid.storyCredits} masal kredisi hesabınıza eklendi.`}
              </Text>
            </View>
          ) : null}

          {waiting ? (
            <View style={styles.card} accessibilityLiveRegion="polite">
              <Text style={styles.name}>Ödemeniz bekleniyor</Text>
              <Text style={styles.text}>
                Ödemeyi tarayıcıda açılan sayfada tamamlayıp buraya dönün. Sonuç
                gelince krediniz kendiliğinden yüklenir.
              </Text>
              <Button
                title="Ödeme sayfasını yeniden aç"
                onPress={() => openPage(waiting.url)}
              />
              <Button
                variant="text"
                title="Başka paket seç"
                onPress={() => setWaiting(null)}
              />
            </View>
          ) : data.packages.length ? (
            <>
              {data.available ? null : (
                <Text style={styles.text}>
                  Satış yakında. Paketleri şimdiden inceleyebilirsiniz.
                </Text>
              )}
              <Text style={styles.text}>
                Her paket Keşfet'i de açar: diğer ailelerin paylaştığı masalları
                okuyup dinleyebilirsiniz. Gelişmiş Paket'te Keşfet reklamsızdır.
              </Text>
              {!data.available || data.account.emailVerified ? null : (
                <Text style={styles.text}>
                  Satın almak için önce e-posta adresinizi doğrulayın.
                </Text>
              )}
              {!data.available || data.hasContact ? null : (
                <View style={styles.card}>
                  <Text style={styles.text}>
                    Ödeme ve fatura için önce telefon ve adresinizi ekleyin.
                  </Text>
                  <Button
                    variant="secondary"
                    title="Telefon ve adres ekle"
                    onPress={() => navigation.navigate('BillingContact')}
                  />
                </View>
              )}
              {data.packages.map(p => (
                <View key={p.code} style={styles.card}>
                  <View style={styles.head}>
                    <Text style={styles.name}>{p.name}</Text>
                    {p.badge ? (
                      <Text style={styles.badge}>{p.badge}</Text>
                    ) : null}
                  </View>
                  <View style={styles.priceRow}>
                    <Text style={styles.price}>{p.price}</Text>
                    {p.listPrice ? (
                      <Text style={styles.listPrice}>{p.listPrice}</Text>
                    ) : null}
                  </View>
                  <Text style={styles.text}>
                    {`${p.storyCredits} Kredi · ${p.storyCredits} Masal${
                      p.maxChildProfiles
                        ? ` · en çok ${p.maxChildProfiles} çocuk profili`
                        : ''
                    }`}
                  </Text>
                  <Text style={styles.text}>
                    {`${p.validityMonths} ay geçerli · Keşfet ${
                      p.adFree ? 'reklamsız' : 'reklamlı'
                    }`}
                  </Text>
                  <Text style={styles.meta}>
                    {`Masal başına ${p.pricePerCredit}${
                      p.savings ? ` · ${p.savings} tasarruf` : ''
                    }`}
                  </Text>
                  {data.available ? (
                    <Button
                      title={`${p.name}: satın al`}
                      loading={buying === p.code}
                      disabled={!canBuy || buying !== null}
                      onPress={() => buy(p.code)}
                    />
                  ) : (
                    <Button
                      variant="secondary"
                      title="Yakında"
                      disabled
                      onPress={() => {}}
                    />
                  )}
                </View>
              ))}
              <Text style={styles.meta}>
                Süre satın aldığınız gün başlar. Süre bitince paketten kalan
                krediler silinir, Keşfet kapanır ve çocuk profili sınırı
                ücretsiz plana döner; oluşturduğunuz masallar ve ekli çocuk
                profilleri kalır. Süre bitmeden yeni paket alırsanız kalan
                kredileriniz en geç biten paketin süresine kadar geçerli olur.
                Kayıtta verilen hediye krediler süresizdir.
              </Text>
              <Text style={styles.meta}>
                Fiyatlara KDV dahildir; tek seferlik ödemedir, abonelik
                değildir.
                {data.available
                  ? ' Kart bilgilerinizi tarayıcıda açılan iyzico sayfasına girersiniz, bizde saklanmaz.'
                  : ''}
              </Text>
            </>
          ) : (
            <Text style={styles.text}>Satın alma bu uygulamada kapalı.</Text>
          )}

          {data.orders.length ? (
            <View style={styles.history}>
              <Text style={styles.sectionTitle} accessibilityRole="header">
                Satın alma geçmişi
              </Text>
              {data.orders.map(o => (
                <View key={o.orderNo} style={styles.order} accessible>
                  <Text style={styles.name}>
                    {`${o.packageName} · ${o.amount}`}
                  </Text>
                  <Text style={styles.meta}>
                    {`${o.statusLabel} · ${orderDate(o.createdAt)} · ${
                      o.storyCredits
                    } kredi`}
                  </Text>
                  <Text style={styles.meta}>{`Sipariş no: ${o.orderNo}`}</Text>
                </View>
              ))}
            </View>
          ) : null}
        </View>
      ) : loadError ? (
        <EmptyState
          icon={<CloudOff size={28} color={colors.ink} />}
          title="Krediler yüklenemedi"
          text={loadError}
          action={
            <Button
              title="Tekrar dene"
              loading={refreshing}
              onPress={refresh}
            />
          }
        />
      ) : (
        <ActivityIndicator
          size="large"
          color={colors.accent}
          accessibilityLabel="Yükleniyor"
        />
      )}
    </Screen>
  );
}

const styles = StyleSheet.create({
  sections: { gap: spacing.md },
  card: {
    gap: spacing.xs,
    padding: spacing.md,
    borderRadius: radius.md,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.hairline,
  },
  success: {
    gap: spacing.xxs,
    padding: spacing.md,
    borderRadius: radius.md,
    backgroundColor: colors.successSoft,
  },
  head: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.xs,
  },
  name: { ...type.bodyStrong, color: colors.ink },
  badge: {
    ...type.label,
    color: colors.ink,
    backgroundColor: colors.accentSoft,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
    overflow: 'hidden',
  },
  priceRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'baseline',
    gap: spacing.xs,
  },
  price: { ...type.display, color: colors.ink },
  listPrice: {
    ...type.body,
    color: colors.inkMuted,
    textDecorationLine: 'line-through',
  },
  text: { ...type.body, color: colors.ink },
  meta: { ...type.label, fontWeight: '400', color: colors.inkMuted },
  history: { gap: spacing.sm, marginTop: spacing.md },
  sectionTitle: { ...type.heading, color: colors.ink },
  order: {
    gap: spacing.xxs,
    paddingTop: spacing.sm,
    borderTopWidth: 1,
    borderTopColor: colors.hairline,
  },
});
