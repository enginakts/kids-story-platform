import { useCallback, useState } from 'react';
import { ActivityIndicator, StyleSheet, View } from 'react-native';
import { useFocusEffect } from '@react-navigation/native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { BookOpen, Pencil, Sparkles } from 'lucide-react-native';
import { listChildren, type Child } from '../../api/children';
import { errorMessage } from '../../api/client';
import { listStories, type StorySummary } from '../../api/stories';
import Button from '../../components/Button';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import type { RootStackParamList } from '../../navigation/types';
import { colors, spacing } from '../../theme';
import { StoryRow } from '../stories/StoryCards';

type Props = NativeStackScreenProps<RootStackParamList, 'ChildStories'>;

/** Bir çocuğun kayıtlı masalları; web'deki çocuk sayfasının karşılığı. */
export default function ChildStoriesScreen({ navigation, route }: Props) {
  const [child, setChild] = useState<Child>(route.params.child);
  const [stories, setStories] = useState<StorySummary[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [refreshing, setRefreshing] = useState(false);
  const childId = route.params.child.id;

  const load = useCallback(async () => {
    try {
      const [children, list] = await Promise.all([
        listChildren(),
        listStories(childId),
      ]);
      const current = children.find(c => c.id === childId);
      if (!current) {
        navigation.goBack(); // profil silindi
        return;
      }
      setChild(current);
      setStories(list);
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, [childId, navigation]);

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

  const create = () => navigation.navigate('CreateStory', { childId });

  return (
    <Screen onRefresh={refresh} refreshing={refreshing}>
      <ScreenHeader
        onBack={navigation.goBack}
        title={child.name}
        subtitle={`${child.age} yaş${
          stories?.length ? ` · ${stories.length} kayıtlı masal` : ''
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
      <FormError message={stories ? error : null} />
      {stories === null ? (
        error ? (
          <EmptyState
            icon={<BookOpen size={28} color={colors.ink} />}
            title="Masallar yüklenemedi"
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
            accessibilityLabel="Masallar yükleniyor"
            style={styles.loading}
          />
        )
      ) : stories.length === 0 ? (
        <EmptyState
          icon={<BookOpen size={28} color={colors.ink} />}
          title={`${child.name} için kayıtlı masal yok`}
          text="Hazırlanan masalı kaydedince burada görünür."
        />
      ) : (
        <View style={styles.list}>
          {stories.map(s => (
            <StoryRow
              key={s.id}
              story={s}
              onOpen={id => navigation.navigate('StoryReader', { storyId: id })}
            />
          ))}
        </View>
      )}
    </Screen>
  );
}

const styles = StyleSheet.create({
  actions: { gap: spacing.sm, marginBottom: spacing.lg },
  list: { gap: spacing.sm },
  loading: { marginTop: spacing.xxl },
});
