import { useCallback, useEffect } from 'react';
import { ActivityIndicator, StyleSheet, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { CircleAlert } from 'lucide-react-native';
import type { StoryDetail } from '../../api/stories';
import Button from '../../components/Button';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import type { RootStackParamList } from '../../navigation/types';
import { colors, spacing, type } from '../../theme';
import { isPending, useStory } from '../stories/useStory';

type Props = NativeStackScreenProps<RootStackParamList, 'StoryProgress'>;

const unfinished = (d: StoryDetail) => isPending(d.story);

/** Masal hazırlanırken bekleme; hazır olunca okuyucu açılır, olmazsa yeniden deneme. */
export default function StoryProgressScreen({ navigation, route }: Props) {
  const { storyId } = route.params;
  const { detail, error, gone } = useStory(storyId, unfinished);
  const story = detail?.story;
  const ready = story?.status === 'COMPLETED';

  useEffect(() => {
    if (ready) navigation.replace('StoryReader', { storyId });
  }, [navigation, ready, storyId]);

  const leave = useCallback(() => navigation.popToTop(), [navigation]);
  const home = (
    <Button variant="secondary" title="Ana sayfaya dön" onPress={leave} />
  );

  if (gone) {
    return (
      <Screen contentStyle={styles.center}>
        <EmptyState
          icon={<CircleAlert size={28} color={colors.ink} />}
          title="Masal açılamadı"
          text={gone}
          action={home}
        />
      </Screen>
    );
  }

  if (story?.status !== 'FAILED') {
    return (
      <Screen contentStyle={styles.center}>
        <View style={styles.waiting} accessibilityLiveRegion="polite">
          <ActivityIndicator
            size="large"
            color={colors.accent}
            accessibilityLabel="Hazırlanıyor"
          />
          <Text style={styles.title} accessibilityRole="header">
            Masalınız hazırlanıyor
          </Text>
          <Text style={styles.text}>
            {story?.childName
              ? `${story.childName} için ${story.theme.toLocaleLowerCase(
                  'tr',
                )} temalı bir masal yazılıyor.`
              : 'Masal yazılıyor.'}{' '}
            Bu ekrandan çıksanız da hazırlanmaya devam eder.
          </Text>
        </View>
        <FormError message={error} />
        {home}
      </Screen>
    );
  }

  return (
    <Screen contentStyle={styles.center}>
      <EmptyState
        icon={<CircleAlert size={28} color={colors.danger} />}
        title="Masal oluşturulamadı"
        text="Bir sorun nedeniyle masal hazırlanamadı. Harcanan kredi hesabınıza iade edildi."
        action={
          <View style={styles.actions}>
            <Button
              title="Yeniden dene"
              onPress={() => navigation.replace('CreateStory')}
            />
            {home}
          </View>
        }
      />
    </Screen>
  );
}

const styles = StyleSheet.create({
  center: { justifyContent: 'center', gap: spacing.lg },
  waiting: { alignItems: 'center', gap: spacing.md },
  title: { ...type.title, color: colors.ink, textAlign: 'center' },
  text: { ...type.body, color: colors.inkMuted, textAlign: 'center' },
  actions: { gap: spacing.sm },
});
