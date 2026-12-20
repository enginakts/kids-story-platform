import { Pressable, StyleSheet, Text, View } from 'react-native';
import { BookOpen, Clapperboard, Heart, Volume2 } from 'lucide-react-native';
import { coverPath, type StorySummary } from '../../api/stories';
import AuthImage from '../../components/AuthImage';
import Button from '../../components/Button';
import { colors, radius, spacing, type } from '../../theme';
import { isPending } from './useStory';

type Props = { story: StorySummary; onOpen: (id: number) => void };

/** "Son üretilen" masalın silinmesine kalan süre. */
export function timeLeft(expiresAt: string, now = Date.now()) {
  const hours = Math.max(
    1,
    Math.ceil((Date.parse(expiresAt) - now) / 3_600_000),
  );
  return `Kaydetmezseniz ${hours} saat içinde silinir.`;
}

const describe = (s: StorySummary) =>
  [s.childName ? `${s.childName} için` : null, s.theme]
    .filter(Boolean)
    .join(' · ');

/** Kaydedilmemiş en yeni masal: kalan süre ve açma düğmesi. */
export function LatestStory({ story, onOpen }: Props) {
  return (
    <View style={styles.latest}>
      <Text style={styles.latestLabel}>Son üretilen</Text>
      <Text style={styles.title}>
        {isPending(story) ? 'Masalınız hazırlanıyor' : story.title}
      </Text>
      <Text style={styles.meta}>{describe(story)}</Text>
      {story.expiresAt && !isPending(story) ? (
        <Text style={styles.meta}>{timeLeft(story.expiresAt)}</Text>
      ) : null}
      <Button
        title={isPending(story) ? 'Durumu gör' : 'Aç ve kaydet'}
        variant="secondary"
        onPress={() => onOpen(story.id)}
      />
    </View>
  );
}

/** Reels paylaşım durumu etiketi; paylaşılmamışsa null. */
function shareLabel(story: StorySummary) {
  switch (story.shareStatus) {
    case 'PUBLISHED':
      return "Keşfet'te";
    case 'PENDING':
      return 'Onay bekliyor';
    default:
      return null;
  }
}

/** Kayıtlı masal satırı. */
export function StoryRow({ story, onOpen }: Props) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={[
        story.title,
        describe(story),
        story.statusLabel,
        story.audioReady ? 'Sesli' : null,
        story.favorite ? 'Favori' : null,
        shareLabel(story),
      ]
        .filter(Boolean)
        .join(', ')}
      accessibilityHint="Masalı açar"
      onPress={() => onOpen(story.id)}
      style={({ pressed }) => [styles.row, pressed && styles.pressed]}
    >
      <View style={styles.cover}>
        <AuthImage
          path={story.coverReady ? coverPath(story.id) : null}
          fallback={<BookOpen size={28} color={colors.inkMuted} />}
        />
      </View>
      <View style={styles.rowText}>
        <Text style={styles.title}>{story.title}</Text>
        <Text style={styles.meta}>{describe(story)}</Text>
        <View style={styles.chips}>
          <Text
            style={[
              styles.chip,
              story.status === 'FAILED' && styles.chipFailed,
            ]}
          >
            {story.statusLabel}
          </Text>
          {story.audioReady ? (
            <View style={styles.audioChip}>
              <Volume2 size={14} color={colors.ink} />
              <Text style={styles.audioText}>Sesli</Text>
            </View>
          ) : null}
          {shareLabel(story) ? (
            <View style={styles.audioChip}>
              <Clapperboard size={14} color={colors.ink} />
              <Text style={styles.audioText}>{shareLabel(story)}</Text>
            </View>
          ) : null}
          {story.favorite ? (
            <View style={styles.audioChip}>
              <Heart size={14} color={colors.accent} fill={colors.accent} />
              <Text style={styles.audioText}>Favori</Text>
            </View>
          ) : null}
        </View>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  latest: {
    gap: spacing.xs,
    padding: spacing.md,
    borderRadius: radius.lg,
    borderWidth: 2,
    borderColor: colors.accentSoft,
    backgroundColor: colors.surface,
  },
  latestLabel: { ...type.label, color: colors.inkMuted },
  row: {
    flexDirection: 'row',
    gap: spacing.md,
    padding: spacing.sm,
    borderRadius: radius.lg,
    borderWidth: 1,
    borderColor: colors.hairline,
    backgroundColor: colors.surface,
  },
  pressed: { backgroundColor: colors.surfaceMuted },
  cover: {
    width: 104,
    minHeight: 104,
    borderRadius: radius.md,
    overflow: 'hidden',
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colors.surfaceMuted,
  },
  rowText: { flex: 1, gap: spacing.xxs, justifyContent: 'center' },
  title: { ...type.heading, color: colors.ink },
  meta: {
    ...type.caption,
    fontSize: 14,
    lineHeight: 20,
    color: colors.inkMuted,
  },
  chips: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    marginTop: spacing.xxs,
  },
  chip: {
    ...type.caption,
    color: colors.ink,
    paddingHorizontal: spacing.xs,
    paddingVertical: 2,
    borderRadius: radius.sm,
    overflow: 'hidden',
    backgroundColor: colors.successSoft,
  },
  chipFailed: { backgroundColor: colors.dangerSoft },
  audioChip: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xxs,
    paddingHorizontal: spacing.xs,
    borderRadius: radius.sm,
    backgroundColor: colors.background,
  },
  audioText: { ...type.caption, color: colors.ink },
});
