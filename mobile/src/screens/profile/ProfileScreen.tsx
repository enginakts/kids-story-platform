import { useCallback, useState, type ReactNode } from 'react';
import {
  ActivityIndicator,
  Linking,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { useFocusEffect, useNavigation } from '@react-navigation/native';
import type { NativeStackNavigationProp } from '@react-navigation/native-stack';
import {
  ChevronRight,
  Coins,
  CloudOff,
  Download,
  ExternalLink,
  KeyRound,
  LogOut,
  MapPin,
  Trash2,
  UserRound,
  UsersRound,
  type LucideIcon,
} from 'lucide-react-native';
import { exportAccount, getAccount, type Account } from '../../api/account';
import { errorMessage } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import Button from '../../components/Button';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import { WEB_BASE_URL } from '../../config';
import { exportText } from '../../media/exportText';
import type { RootStackParamList } from '../../navigation/types';
import { colors, radius, spacing, type } from '../../theme';
import AccountGate from '../create/AccountGate';

const memberSince = (iso: string) =>
  new Date(iso).toLocaleDateString('tr-TR', {
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });

export default function ProfileScreen() {
  const navigation =
    useNavigation<NativeStackNavigationProp<RootStackParamList>>();
  const { logout } = useAuth();
  const [account, setAccount] = useState<Account | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [refreshing, setRefreshing] = useState(false);
  const [exporting, setExporting] = useState(false);
  const [leaving, setLeaving] = useState(false);

  const load = useCallback(async () => {
    try {
      setAccount(await getAccount());
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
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

  const download = async () => {
    setExporting(true);
    setError(null);
    try {
      const data = await exportAccount();
      const done = await exportText(
        'masal-dunyasi-verilerim.json',
        JSON.stringify(data, null, 2),
      );
      if (!done)
        setError(
          'Verileriniz telefondan paylaşılamayacak kadar büyük. Web sitesindeki Profilim sayfasından indirebilirsiniz.',
        );
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setExporting(false);
    }
  };

  const openKvkk = () =>
    Linking.openURL(`${WEB_BASE_URL}/kvkk`).catch(() =>
      setError('Aydınlatma metni açılamadı.'),
    );

  return (
    <Screen withTabBar onRefresh={refresh} refreshing={refreshing}>
      <ScreenHeader title="Profil" subtitle="Hesap bilgileriniz ve ayarlar." />
      <View style={styles.sections}>
        {account ? (
          <>
            <FormError message={error} />
            <View style={styles.card}>
              <View style={styles.identity}>
                <Text style={styles.name}>
                  {account.firstName} {account.lastName}
                </Text>
                <Text style={styles.meta}>{account.email}</Text>
                <Text style={styles.meta}>
                  {memberSince(account.memberSince)} tarihinden beri üye
                </Text>
              </View>
              <View style={styles.stats}>
                <Stat value={account.children} label="çocuk" />
                <Stat value={account.stories} label="kayıtlı masal" />
                <Stat value={account.storyCredits} label="masal kredisi" />
                <Stat
                  value={account.interactiveCredits}
                  label="etkileşimli masal kredisi"
                />
              </View>
            </View>
            {account.emailVerified ? null : (
              <AccountGate
                account={account}
                onRecheck={async () => setAccount(await getAccount())}
              />
            )}
            <Section title="Aile">
              <Row
                icon={UsersRound}
                title="Çocuklarım"
                onPress={() => navigation.navigate('Children')}
              />
            </Section>
            <Section title="Hesap">
              <Row
                icon={UserRound}
                title="Ad ve soyad"
                onPress={() => navigation.navigate('EditName', { account })}
              />
              <Row
                icon={MapPin}
                title="Telefon ve adres"
                onPress={() => navigation.navigate('BillingContact')}
              />
              {account.packagesVisible ? (
                <Row
                  icon={Coins}
                  title="Kredi paketleri"
                  onPress={() => navigation.navigate('Credits')}
                />
              ) : null}
              <Row
                icon={KeyRound}
                title={
                  account.hasPassword ? 'Parola değiştir' : 'Parola belirle'
                }
                onPress={() =>
                  navigation.navigate('ChangePassword', {
                    hasPassword: account.hasPassword,
                  })
                }
              />
            </Section>
          </>
        ) : error ? (
          <EmptyState
            icon={<CloudOff size={28} color={colors.ink} />}
            title="Hesap bilgileri yüklenemedi"
            text={error}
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

        <Section
          title="Gizlilik ve veri"
          note="Verileriniz: hesap ve iletişim bilgileriniz, siparişleriniz, çocuklarınızın takma adları ve masal metinleri (JSON). Resim ve sesler dahil değildir."
        >
          <Row
            icon={ExternalLink}
            title="KVKK aydınlatma metni"
            onPress={openKvkk}
          />
          <Row
            icon={Download}
            title="Verilerimi dışa aktar"
            busy={exporting}
            onPress={download}
          />
        </Section>

        <Button
          variant="secondary"
          title="Çıkış yap"
          icon={<LogOut size={18} color={colors.ink} />}
          loading={leaving}
          onPress={async () => {
            setLeaving(true);
            await logout();
          }}
        />
        {account ? (
          <Button
            variant="danger"
            title="Hesabımı sil"
            icon={<Trash2 size={18} color={colors.danger} />}
            onPress={() =>
              navigation.navigate('DeleteAccount', {
                hasPassword: account.hasPassword,
              })
            }
          />
        ) : null}
      </View>
    </Screen>
  );
}

function Stat({ value, label }: { value: number; label: string }) {
  return (
    <View
      style={styles.stat}
      accessible
      accessibilityLabel={`${value} ${label}`}
    >
      <Text style={styles.statValue}>{value}</Text>
      <Text style={styles.meta}>{label}</Text>
    </View>
  );
}

function Section({
  title,
  note,
  children,
}: {
  title: string;
  note?: string;
  children: ReactNode;
}) {
  return (
    <View style={styles.section}>
      <Text style={styles.sectionTitle} accessibilityRole="header">
        {title}
      </Text>
      <View style={styles.rows}>{children}</View>
      {note ? <Text style={styles.meta}>{note}</Text> : null}
    </View>
  );
}

type RowProps = {
  icon: LucideIcon;
  title: string;
  onPress: () => void;
  busy?: boolean;
};

function Row({ icon: Icon, title, onPress, busy = false }: RowProps) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={title}
      accessibilityState={{ busy, disabled: busy }}
      disabled={busy}
      onPress={onPress}
      style={({ pressed }) => [styles.row, pressed && styles.pressed]}
    >
      <Icon size={22} color={colors.ink} />
      <Text style={styles.rowTitle}>{title}</Text>
      {busy ? (
        <ActivityIndicator color={colors.ink} />
      ) : (
        <ChevronRight size={20} color={colors.inkMuted} />
      )}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  sections: { gap: spacing.lg },
  card: {
    gap: spacing.md,
    padding: spacing.md,
    borderRadius: radius.lg,
    borderWidth: 1,
    borderColor: colors.hairline,
    backgroundColor: colors.surface,
  },
  identity: { gap: spacing.xxs },
  name: { ...type.heading, color: colors.ink },
  meta: {
    ...type.caption,
    fontSize: 14,
    lineHeight: 20,
    color: colors.inkMuted,
  },
  stats: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'space-between',
    rowGap: spacing.sm,
  },
  stat: {
    width: '48.3%',
    padding: spacing.sm,
    borderRadius: radius.md,
    backgroundColor: colors.background,
  },
  statValue: { ...type.title, color: colors.ink },
  section: { gap: spacing.xs },
  sectionTitle: { ...type.heading, color: colors.ink },
  rows: {
    borderRadius: radius.lg,
    borderWidth: 1,
    borderColor: colors.hairline,
    backgroundColor: colors.surface,
    overflow: 'hidden',
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
    minHeight: 56,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.xs,
  },
  pressed: { backgroundColor: colors.surfaceMuted },
  rowTitle: { flex: 1, ...type.bodyStrong, color: colors.ink },
});
