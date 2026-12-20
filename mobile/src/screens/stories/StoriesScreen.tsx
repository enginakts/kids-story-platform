import { useCallback, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  Pressable,
  RefreshControl,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { useFocusEffect, useNavigation } from '@react-navigation/native';
import type { NativeStackNavigationProp } from '@react-navigation/native-stack';
import { BookOpen, CloudOff, Heart } from 'lucide-react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { errorMessage } from '../../api/client';
import {
  getLatestUnsaved,
  listStories,
  type StorySummary,
} from '../../api/stories';
import { useBottomNavHeight } from '../../components/BottomNav';
import Button from '../../components/Button';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import ScreenHeader from '../../components/ScreenHeader';
import type { RootStackParamList } from '../../navigation/types';
import { colors, radius, spacing, touch, type } from '../../theme';
import { LatestStory, StoryRow } from './StoryCards';

export default function StoriesScreen() {
  const navigation =
    useNavigation<NativeStackNavigationProp<RootStackParamList>>();
  const insets = useSafeAreaInsets();
  const navHeight = useBottomNavHeight();
  const [stories, setStories] = useState<StorySummary[] | null>(null);
  const [latest, setLatest] = useState<StorySummary | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [refreshing, setRefreshing] = useState(false);
  const [onlyFavorites, setOnlyFavorites] = useState(false);
  const favoriteCount = stories?.filter(s => s.favorite).length ?? 0;
  const showFavorites = onlyFavorites && favoriteCount > 0;
  const visible = showFavorites ? stories?.filter(s => s.favorite) : stories;

  const load = useCallback(async () => {
    try {
      const [saved, unsaved] = await Promise.all([
        listStories(),
        getLatestUnsaved(),
      ]);
      setStories(saved);
      setLatest(unsaved ?? null);
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, []);

  // Okuyucudan dönünce kaydedilen ya da silinen masal listeye yansısın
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

  const open = (storyId: number) =>
    navigation.navigate('StoryReader', { storyId });

  const header = (
    <View style={styles.header}>
      <ScreenHeader
        title="Masallarım"
        subtitle={
          stories?.length
            ? `${stories.length} kayıtlı masal`
            : 'Kaydettiğiniz masallar burada durur.'
        }
      />
      {latest ? <LatestStory story={latest} onOpen={open} /> : null}
      {favoriteCount > 0 ? (
        <View
          style={styles.filters}
          accessibilityRole="tablist"
          accessibilityLabel="Masal listesi"
        >
          {[
            { on: false, label: `Tümü (${stories?.length ?? 0})` },
            { on: true, label: `Favoriler (${favoriteCount})` },
          ].map(f => {
            const selected = showFavorites === f.on;
            return (
              <Pressable
                key={f.label}
                accessibilityRole="tab"
                accessibilityState={{ selected }}
                aria-selected={selected}
                onPress={() => setOnlyFavorites(f.on)}
                style={[styles.filter, selected && styles.filterOn]}
              >
                {f.on ? (
                  <Heart
                    size={16}
                    color={selected ? colors.onInk : colors.accent}
                    fill={selected ? colors.onInk : colors.accent}
                  />
                ) : null}
                <Text
                  style={[styles.filterText, selected && styles.filterTextOn]}
                >
                  {f.label}
                </Text>
              </Pressable>
            );
          })}
        </View>
      ) : null}
      {stories ? <FormError message={error} /> : null}
    </View>
  );

  const empty = error ? (
    <EmptyState
      icon={<CloudOff size={28} color={colors.ink} />}
      title="Masallar yüklenemedi"
      text={error}
      action={
        <Button title="Tekrar dene" loading={refreshing} onPress={refresh} />
      }
    />
  ) : stories === null ? (
    <ActivityIndicator
      size="large"
      color={colors.accent}
      accessibilityLabel="Yükleniyor"
      style={styles.loading}
    />
  ) : (
    <EmptyState
      icon={<BookOpen size={28} color={colors.ink} />}
      title="Henüz kayıtlı masalınız yok"
      text="Çocuğunuzu, kahramanı ve temayı seçin; hazırlanan masalı kaydedince burada görünür."
      action={
        <Button
          title="Hikaye oluştur"
          onPress={() => navigation.navigate('CreateStory')}
        />
      }
    />
  );

  return (
    <FlatList
      style={[styles.root, { marginTop: insets.top }]}
      contentContainerStyle={[
        styles.content,
        {
          paddingBottom: navHeight + spacing.lg,
        },
      ]}
      data={visible ?? []}
      keyExtractor={s => String(s.id)}
      renderItem={({ item }) => <StoryRow story={item} onOpen={open} />}
      ListHeaderComponent={header}
      ListEmptyComponent={empty}
      showsVerticalScrollIndicator={false}
      refreshControl={
        <RefreshControl
          refreshing={refreshing}
          onRefresh={refresh}
          tintColor={colors.accent}
          colors={[colors.accent]}
        />
      }
    />
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, backgroundColor: colors.background },
  content: {
    flexGrow: 1,
    width: '100%',
    maxWidth: 640,
    alignSelf: 'center',
    paddingTop: spacing.md,
    paddingHorizontal: spacing.lg,
    gap: spacing.sm,
  },
  header: { gap: spacing.sm },
  filters: { flexDirection: 'row', gap: spacing.xs, marginBottom: spacing.xxs },
  filter: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xxs,
    minHeight: touch.min,
    paddingHorizontal: spacing.md,
    borderRadius: radius.pill,
    borderWidth: 1.5,
    borderColor: colors.border,
    backgroundColor: colors.surface,
  },
  filterOn: { backgroundColor: colors.ink, borderColor: colors.ink },
  filterText: { ...type.label, color: colors.ink },
  filterTextOn: { color: colors.onInk },
  loading: { marginTop: spacing.xxl },
});
