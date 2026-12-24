import { useCallback, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  RefreshControl,
  StyleSheet,
  View,
} from 'react-native';
import { useFocusEffect } from '@react-navigation/native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { BookOpen, Pencil, Sparkles } from 'lucide-react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { listChildren, type Child } from '../../api/children';
import { errorMessage } from '../../api/client';
import Button from '../../components/Button';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import ScreenHeader from '../../components/ScreenHeader';
import type { RootStackParamList } from '../../navigation/types';
import { colors, spacing } from '../../theme';
import { StoryRow } from '../stories/StoryCards';
import { usePagedStories } from '../stories/usePagedStories';

type Props = NativeStackScreenProps<RootStackParamList, 'ChildStories'>;

/** Bir çocuğun kayıtlı masalları; web'deki çocuk sayfasının karşılığı. */
export default function ChildStoriesScreen({ navigation, route }: Props) {
  const [child, setChild] = useState<Child>(route.params.child);
  const [error, setError] = useState<string | null>(null);
  const [refreshing, setRefreshing] = useState(false);
  const insets = useSafeAreaInsets();
  const childId = route.params.child.id;
  const list = usePagedStories(childId);
  const { stories, load: loadList } = list;
  const problem = error ?? list.error;

  const load = useCallback(async () => {
    try {
      const [children] = await Promise.all([listChildren(), loadList()]);
      const current = children.find(c => c.id === childId);
      if (!current) {
        navigation.goBack(); // profil silindi
        return;
      }
      setChild(current);
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, [childId, loadList, navigation]);

  // Düzenlemeden ya da okuyucudan dönünce tazelenir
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
  const create = () => navigation.navigate('CreateStory', { childId });

  const header = (
    <View>
      <ScreenHeader
        onBack={navigation.goBack}
        title={child.name}
        subtitle={`${child.age} yaş${
          stories?.length
            ? ` · ${stories.length}${list.hasMore ? '+' : ''} kayıtlı masal`
            : ''
        }`}
      />
      <View style={styles.actions}>
        <Button
          title={`${child.name} için masal oluştur`}
          icon={<Sparkles size={20} color={colors.onAccent} />}
          onPress={create}
        />
        <Button
          variant="secondary"
          title="Profili düzenle"
          icon={<Pencil size={18} color={colors.ink} />}
          onPress={() => navigation.navigate('ChildForm', { child })}
        />
      </View>
      <FormError message={stories ? problem : null} />
    </View>
  );

  const empty =
    stories === null ? (
      problem ? (
        <EmptyState
          icon={<BookOpen size={28} color={colors.ink} />}
          title="Masallar yüklenemedi"
          text={problem}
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
          accessibilityLabel="Masallar yükleniyor"
          style={styles.loading}
        />
      )
    ) : (
      <EmptyState
        icon={<BookOpen size={28} color={colors.ink} />}
        title={`${child.name} için kayıtlı masal yok`}
        text="Hazırlanan masalı kaydedince burada görünür."
      />
    );

  return (
    <FlatList
      style={[styles.root, { marginTop: insets.top }]}
      contentContainerStyle={[
        styles.content,
        { paddingBottom: insets.bottom + spacing.lg },
      ]}
      data={stories ?? []}
      keyExtractor={s => String(s.id)}
      renderItem={({ item }) => <StoryRow story={item} onOpen={open} />}
      ListHeaderComponent={header}
      ListEmptyComponent={empty}
      onEndReached={list.loadMore}
      onEndReachedThreshold={0.5}
      ListFooterComponent={
        list.loadingMore ? (
          <ActivityIndicator
            color={colors.accent}
            accessibilityLabel="Daha fazla masal yükleniyor"
          />
        ) : undefined
      }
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
  actions: { gap: spacing.sm, marginBottom: spacing.lg },
  loading: { marginTop: spacing.xxl },
});
