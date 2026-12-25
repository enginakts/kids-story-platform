import { useCallback, useState } from 'react';
import {
  Pressable,
  StyleSheet,
  Text,
  View,
  useWindowDimensions,
} from 'react-native';
import { useFocusEffect, useNavigation } from '@react-navigation/native';
import type { NativeStackNavigationProp } from '@react-navigation/native-stack';
import {
  BookHeart,
  Plus,
  Sparkles,
  UserRoundPlus,
  type LucideIcon,
} from 'lucide-react-native';
import { getAccount, type Account } from '../../api/account';
import { listChildren, type Child } from '../../api/children';
import { errorMessage } from '../../api/client';
import {
  getLatestUnsaved,
  getStoryCounts,
  listStories,
  type StorySummary,
} from '../../api/stories';
import Button from '../../components/Button';
import ChildAvatar from '../../components/ChildAvatar';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import type { RootStackParamList } from '../../navigation/types';
import { colors, radius, spacing, type } from '../../theme';
import AccountGate, { isBlocked } from '../create/AccountGate';
import { LatestStory, StoryRow } from '../stories/StoryCards';

const STEPS: { icon: LucideIcon; title: string; text: string }[] = [
  {
    icon: UserRoundPlus,
    title: 'Çocuğunuzu tanıtın',
    text: 'Yaşını, sevdiği hayvanları ve renkleri ekleyin.',
  },
  {
    icon: Sparkles,
    title: 'Kahramanı ve mekânı seçin',
    text: 'Tema, anlatım biçimi ve uzunluğu belirleyin.',
  },
  {
    icon: BookHeart,
    title: 'Birlikte okuyun ve dinleyin',
    text: 'Resimli sahneler ve seslendirmeyle masal hazır.',
  },
];

/** Ana sayfada gösterilen kayıtlı masal sayısı. */
const RECENT = 3;

export function greeting(hour: number) {
  if (hour >= 5 && hour < 11)
    return { hello: 'Günaydın', lead: 'Bugün hangi masalı okuyalım?' };
  if (hour >= 11 && hour < 17)
    return { hello: 'İyi günler', lead: 'Bugün hangi masalı okuyalım?' };
  if (hour >= 17 && hour < 21)
    return { hello: 'İyi akşamlar', lead: 'Bu akşam hangi masalı okuyalım?' };
  return { hello: 'İyi geceler', lead: 'Bu gece hangi masalı okuyalım?' };
}

type Data = {
  account: Account;
  children: Child[];
  stories: StorySummary[];
  storyCount: number;
  latest: StorySummary | null;
};

export default function HomeScreen() {
  // büyük yazıda adlar kesilmesin diye kutular yazıyla birlikte genişler
  const { fontScale } = useWindowDimensions();
  const tile = { width: 80 * Math.min(Math.max(fontScale, 1), 1.6) };
  const navigation =
    useNavigation<NativeStackNavigationProp<RootStackParamList>>();
  const [data, setData] = useState<Data | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(async () => {
    try {
      const [account, children, stories, counts, latest] = await Promise.all([
        getAccount(),
        listChildren(),
        listStories(),
        getStoryCounts(),
        getLatestUnsaved(),
      ]);
      setData({
        account,
        children,
        stories,
        storyCount: counts.saved,
        latest: latest ?? null,
      });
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

  const recheck = async () => {
    const account = await getAccount();
    setData(d => d && { ...d, account });
  };

  const open = (storyId: number) =>
    navigation.navigate('StoryReader', { storyId });
  const { hello, lead } = greeting(new Date().getHours());
  const hasStories = !!data && (data.stories.length > 0 || !!data.latest);

  return (
    <Screen withTabBar onRefresh={refresh} refreshing={refreshing}>
      <Text style={styles.greeting} accessibilityRole="header">
        {data ? `${hello}, ${data.account.firstName}` : hello}
      </Text>
      <Text style={styles.lead}>{lead}</Text>

      <View style={styles.sections}>
        {error ? (
          <View style={styles.group}>
            <FormError message={error} />
            <Button
              variant="secondary"
              title="Tekrar dene"
              loading={refreshing}
              onPress={refresh}
            />
          </View>
        ) : null}
        {data && isBlocked(data.account) ? (
          <AccountGate
            account={data.account}
            onRecheck={recheck}
            onBuy={() => navigation.navigate('Credits')}
          />
        ) : null}

        {data?.account.planNotice ? (
          <View style={styles.group} accessibilityRole="alert">
            <Text style={styles.planNotice}>{data.account.planNotice}</Text>
            <Button
              variant="secondary"
              title="Paketleri gör"
              onPress={() => navigation.navigate('Credits')}
            />
          </View>
        ) : null}

        <View style={styles.hero}>
          <Text style={styles.heroTitle}>Çocuğunuza özel yeni bir masal</Text>
          <Text style={styles.heroText}>
            Birkaç seçim yapın; yapay zekâ resimli ve sesli bir masal
            hazırlasın.
          </Text>
          <Button
            title="Hikaye oluştur"
            onPress={() => navigation.navigate('CreateStory')}
          />
          {data && !isBlocked(data.account) ? (
            <Text style={styles.heroNote}>
              Kalan masal krediniz: {data.account.storyCredits}
            </Text>
          ) : null}
        </View>

        {data ? (
          <View style={styles.group}>
            <Heading>
              {data.children.length
                ? 'Kim için masal yapalım?'
                : 'Çocuklarınız'}
            </Heading>
            <View style={styles.children}>
              {data.children.map(c => (
                <Pressable
                  key={c.id}
                  accessibilityRole="button"
                  accessibilityLabel={`${c.name} için masal oluştur`}
                  onPress={() =>
                    navigation.navigate('CreateStory', { childId: c.id })
                  }
                  style={({ pressed }) => [
                    styles.child,
                    tile,
                    pressed && styles.pressed,
                  ]}
                >
                  <ChildAvatar id={c.id} name={c.name} />
                  <Text style={styles.childName} numberOfLines={1}>
                    {c.name}
                  </Text>
                </Pressable>
              ))}
              <Pressable
                accessibilityRole="button"
                accessibilityLabel="Çocuk ekle"
                onPress={() => navigation.navigate('ChildForm')}
                style={({ pressed }) => [
                  styles.child,
                  tile,
                  pressed && styles.pressed,
                ]}
              >
                <View style={styles.add}>
                  <Plus size={24} color={colors.ink} />
                </View>
                <Text style={styles.childName}>Ekle</Text>
              </Pressable>
            </View>
            {data.children.length ? (
              <Button
                variant="text"
                title="Çocuk profillerini yönet"
                onPress={() => navigation.navigate('Children')}
              />
            ) : null}
          </View>
        ) : null}

        {data && hasStories ? (
          <View style={styles.group}>
            <Heading>Son masallar</Heading>
            {data.latest ? (
              <LatestStory story={data.latest} onOpen={open} />
            ) : null}
            {data.stories.slice(0, RECENT).map(s => (
              <StoryRow key={s.id} story={s} onOpen={open} />
            ))}
            {data.stories.length > RECENT ? (
              <Button
                variant="text"
                title={`Bütün masallar (${data.storyCount})`}
                onPress={() =>
                  navigation.navigate('Tabs', { screen: 'Stories' })
                }
              />
            ) : null}
          </View>
        ) : null}

        {data && !hasStories ? (
          <View style={styles.group}>
            <Heading>Nasıl çalışır</Heading>
            {STEPS.map(({ icon: Icon, title, text }, i) => (
              <View key={title} style={styles.step}>
                <View
                  style={styles.stepIcon}
                  importantForAccessibility="no-hide-descendants"
                  accessibilityElementsHidden
                >
                  <Icon size={22} color={colors.ink} />
                </View>
                <View style={styles.stepBody}>
                  <Text style={styles.stepTitle}>
                    {i + 1}. {title}
                  </Text>
                  <Text style={styles.stepText}>{text}</Text>
                </View>
              </View>
            ))}
          </View>
        ) : null}
      </View>
    </Screen>
  );
}

function Heading({ children }: { children: string }) {
  return (
    <Text style={styles.heading} accessibilityRole="header">
      {children}
    </Text>
  );
}

const styles = StyleSheet.create({
  greeting: { ...type.display, color: colors.ink },
  lead: { ...type.body, color: colors.inkMuted, marginTop: spacing.xxs },
  sections: { gap: spacing.lg, marginTop: spacing.lg },
  group: { gap: spacing.sm },
  heading: { ...type.heading, color: colors.ink },
  hero: {
    padding: spacing.lg,
    gap: spacing.md,
    borderRadius: radius.lg,
    backgroundColor: colors.ink,
  },
  heroTitle: { ...type.title, color: colors.background },
  heroText: { ...type.body, color: colors.surfaceMuted },
  planNotice: { ...type.body, color: colors.ink },
  heroNote: { ...type.label, color: colors.surfaceMuted, textAlign: 'center' },
  children: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  child: {
    alignItems: 'center',
    gap: spacing.xxs,
    paddingVertical: spacing.xs,
    borderRadius: radius.md,
  },
  pressed: { backgroundColor: colors.surfaceMuted },
  childName: { ...type.label, color: colors.ink },
  add: {
    width: 52,
    height: 52,
    borderRadius: 26,
    borderWidth: 1.5,
    borderColor: colors.border,
    backgroundColor: colors.surface,
    alignItems: 'center',
    justifyContent: 'center',
  },
  step: {
    flexDirection: 'row',
    gap: spacing.md,
    alignItems: 'center',
    padding: spacing.md,
    borderRadius: radius.md,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.hairline,
  },
  stepIcon: {
    width: 44,
    height: 44,
    borderRadius: 22,
    backgroundColor: colors.background,
    alignItems: 'center',
    justifyContent: 'center',
  },
  stepBody: { flex: 1 },
  stepTitle: { ...type.bodyStrong, color: colors.ink },
  stepText: {
    ...type.caption,
    fontSize: 14,
    lineHeight: 20,
    color: colors.inkMuted,
  },
});
