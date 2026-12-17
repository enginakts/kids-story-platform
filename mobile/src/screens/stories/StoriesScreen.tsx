import { useCallback, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  RefreshControl,
  StyleSheet,
  View,
} from 'react-native';
import { useFocusEffect, useNavigation } from '@react-navigation/native';
import type { NativeStackNavigationProp } from '@react-navigation/native-stack';
import { BookOpen, CloudOff } from 'lucide-react-native';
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
import { colors, spacing } from '../../theme';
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
      data={stories ?? []}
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
  loading: { marginTop: spacing.xxl },
});
