import { memo, useState, type ReactNode } from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import type { MediaProgress, StoryScene } from '../../api/stories';
import AuthImage from '../../components/AuthImage';
import Button from '../../components/Button';
import {
  colors,
  night as nightColors,
  radius,
  spacing,
  touch,
  type,
} from '../../theme';
import type { WordRange } from './reading';

/* Okuyucunun parçaları: sahne sayfası, ses/resim durumu ve simge düğmesi. */

/** Ekranda olmayan sayfalar ekran okuyucuya kapalıdır. */
export function Page({
  width,
  height,
  current,
  children,
}: {
  width: number;
  /** Görünen alanın yüksekliği: uzun metin sayfanın içinde kayar. */
  height: number | undefined;
  current: boolean;
  children: ReactNode;
}) {
  return (
    <View
      style={{ width, height }}
      accessibilityElementsHidden={!current}
      importantForAccessibility={current ? 'auto' : 'no-hide-descendants'}
      aria-hidden={!current}
    >
      {children}
    </View>
  );
}

type ScenePageProps = {
  scene: StoryScene;
  wide: boolean;
  /** Yalnızca açık ve komşu sahnelerin resmi indirilir. */
  near: boolean;
  preparing: boolean;
  word: WordRange | null;
  night: boolean;
};

export const ScenePage = memo(
  ({ scene, wide, near, preparing, word, night }: ScenePageProps) => {
    const { text } = scene;
    return (
      <View style={[styles.scene, wide && styles.sceneWide]}>
        <View
          style={[styles.art, wide && styles.artWide, night && styles.artNight]}
        >
          <AuthImage
            path={near ? scene.imageUrl : null}
            label={`Sahne ${scene.sceneNumber} resmi`}
            fallback={
              <Text style={[styles.artNote, night && styles.mutedNight]}>
                {scene.imageUrl
                  ? ''
                  : preparing
                  ? 'Resim çiziliyor…'
                  : 'Bu sahnenin resmi yok.'}
              </Text>
            }
          />
        </View>
        <ScrollView
          style={styles.textBox}
          contentContainerStyle={styles.textContent}
        >
          <Text style={[styles.text, night && styles.textNight]}>
            {word ? (
              <>
                {text.slice(0, word.start)}
                <Text style={[styles.word, night && styles.wordNight]}>
                  {text.slice(word.start, word.end)}
                </Text>
                <Text style={[styles.unread, night && styles.mutedNight]}>
                  {text.slice(word.end)}
                </Text>
              </>
            ) : (
              text
            )}
          </Text>
        </ScrollView>
      </View>
    );
  },
);
ScenePage.displayName = 'ScenePage';

type MediaNoteProps = {
  progress: MediaProgress;
  preparing: string;
  failed: string;
  action: string;
  onPress: () => Promise<void>;
  inverse?: boolean;
};

const canRequest = (p: MediaProgress) =>
  p.status === 'NONE' || p.status === 'PARTIAL' || p.status === 'FAILED';

/** Ses ya da resimler hazır değilken durum ve yeniden deneme; hepsi hazırsa görünmez. */
export function MediaNote({
  progress,
  preparing,
  failed,
  action,
  onPress,
  inverse = false,
}: MediaNoteProps) {
  const [busy, setBusy] = useState(false);
  if (progress.status === 'READY') return null;
  const retry = canRequest(progress);
  return (
    <View style={styles.note}>
      <Text
        style={[styles.noteText, inverse && styles.mutedNight]}
        accessibilityLiveRegion="polite"
      >
        {retry ? failed : preparing}
      </Text>
      {retry ? (
        <Button
          variant="text"
          inverse={inverse}
          title={action}
          loading={busy}
          onPress={async () => {
            setBusy(true);
            await onPress();
            setBusy(false);
          }}
        />
      ) : null}
    </View>
  );
}

type IconButtonProps = {
  label: string;
  onPress: () => void;
  disabled?: boolean;
  /** Aç/kapa düğmesi (ör. favori): ekran okuyucuya seçili olup olmadığı söylenir. */
  selected?: boolean;
  children: ReactNode;
};

export function IconButton({
  label,
  onPress,
  disabled = false,
  selected,
  children,
}: IconButtonProps) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ disabled, selected }}
      disabled={disabled}
      onPress={onPress}
      style={({ pressed }) => [
        styles.icon,
        pressed && styles.iconPressed,
        disabled && styles.off,
      ]}
    >
      {children}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  artNight: { backgroundColor: nightColors.surface },
  textNight: { color: nightColors.ink },
  mutedNight: { color: nightColors.inkMuted },
  wordNight: { color: nightColors.background },
  icon: {
    width: touch.min,
    height: touch.min,
    borderRadius: touch.min / 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  iconPressed: { backgroundColor: colors.surfaceMuted },
  off: { opacity: 0.35 },
  scene: {
    flex: 1,
    minHeight: 0,
    width: '100%',
    maxWidth: 720,
    alignSelf: 'center',
    paddingHorizontal: spacing.lg,
    paddingVertical: spacing.xs,
    gap: spacing.md,
  },
  sceneWide: { flexDirection: 'row', maxWidth: 1100 },
  art: {
    width: '100%',
    aspectRatio: 4 / 3,
    maxHeight: '55%',
    borderRadius: radius.lg,
    overflow: 'hidden',
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colors.surfaceMuted,
  },
  artWide: {
    flex: 1,
    aspectRatio: undefined,
    height: '100%',
    maxHeight: '100%',
  },
  artNote: { ...type.body, color: colors.inkMuted },
  textBox: { flex: 1, minHeight: 0 },
  textContent: { paddingBottom: spacing.md },
  text: { ...type.body, fontSize: 20, lineHeight: 32, color: colors.ink },
  word: { backgroundColor: colors.accentSoft },
  unread: { color: colors.inkMuted },
  note: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  noteText: { ...type.caption, color: colors.inkMuted },
});
