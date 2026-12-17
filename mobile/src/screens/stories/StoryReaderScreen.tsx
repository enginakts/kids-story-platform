import {
  memo,
  useCallback,
  useEffect,
  useRef,
  useState,
  type ReactNode,
} from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
  type NativeScrollEvent,
  type NativeSyntheticEvent,
  type ScrollViewInstance,
} from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import {
  BookHeart,
  ChevronLeft,
  ChevronRight,
  CircleAlert,
  CircleCheck,
  Pause,
  Play,
  X,
} from 'lucide-react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { ApiError, errorMessage } from '../../api/client';
import {
  discardStory,
  requestAudio,
  requestImages,
  saveStory,
  STORY_TITLE_MAX,
  type MediaProgress,
  type StoryDetail,
  type StoryScene,
} from '../../api/stories';
import AuthImage from '../../components/AuthImage';
import Button from '../../components/Button';
import Checkbox from '../../components/Checkbox';
import ConfirmDialog from '../../components/ConfirmDialog';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import TextField from '../../components/TextField';
import { useReducedMotion } from '../../hooks/useReducedMotion';
import ScenePlayer from '../../media/ScenePlayer';
import type { RootStackParamList } from '../../navigation/types';
import { colors, radius, spacing, touch, type } from '../../theme';
import { wordAt, type WordRange } from './reading';
import { isPending, useStory } from './useStory';

type Props = NativeStackScreenProps<RootStackParamList, 'StoryReader'>;

/** Sahne bitince sayfa çevrilmeden önceki kısa nefes. */
const TURN_DELAY_MS = 700;

const unfinished = (d: StoryDetail) =>
  isPending(d.story) ||
  d.audio.status === 'PREPARING' ||
  d.images.status === 'PREPARING';

const canRequest = (p: MediaProgress) =>
  p.status === 'NONE' || p.status === 'PARTIAL' || p.status === 'FAILED';

export default function StoryReaderScreen({ navigation, route }: Props) {
  const { storyId } = route.params;
  const { detail, error, gone, reload } = useStory(storyId, unfinished);
  const notReady = !!detail && detail.story.status !== 'COMPLETED';

  // Henüz hazırlanan (ya da başarısız olan) masalı bekleme ekranı gösterir
  useEffect(() => {
    if (notReady) navigation.replace('StoryProgress', { storyId });
  }, [navigation, notReady, storyId]);

  if (detail && !notReady)
    return <Reader detail={detail} reload={reload} navigation={navigation} />;

  const message = gone ?? error;
  return (
    <Screen contentStyle={styles.center}>
      {message ? (
        <EmptyState
          icon={<CircleAlert size={28} color={colors.ink} />}
          title="Masal açılamadı"
          text={message}
          action={
            <View style={styles.actions}>
              {gone ? null : <Button title="Tekrar dene" onPress={reload} />}
              <Button
                variant="secondary"
                title="Geri dön"
                onPress={() => navigation.goBack()}
              />
            </View>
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

type ReaderProps = {
  detail: StoryDetail;
  reload: () => void;
  navigation: Props['navigation'];
};

function Reader({ detail, reload, navigation }: ReaderProps) {
  const { story, scenes, audio, images } = detail;
  const insets = useSafeAreaInsets();
  const { width, height } = useWindowDimensions();
  const reducedMotion = useReducedMotion();
  const wide = width > height;
  const compact = wide && height < 500; // yatay tutulan telefon: kontroller tek satır
  const [pageHeight, setPageHeight] = useState<number>();

  const [index, setIndex] = useState(0); // scenes.length: masalın sonu
  const [playing, setPlaying] = useState(false);
  const [started, setStarted] = useState(false); // bu sahnenin sesi yüklendi mi
  const [finished, setFinished] = useState(false); // ses sonuna kadar çalındı
  const [run, setRun] = useState(0); // değişince oynatıcı baştan kurulur
  const [word, setWord] = useState<WordRange | null>(null);
  const [auto, setAuto] = useState(true);
  const [problem, setProblem] = useState<string | null>(null);
  const [dialog, setDialog] = useState<'save' | 'discard' | null>(null);

  const pager = useRef<ScrollViewInstance>(null);
  const scrollingTo = useRef<number | null>(null); // düğmeyle çevrilirken ara konumlar sayfa sayılmasın
  const turn = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
  useEffect(() => () => clearTimeout(turn.current), []);

  const scene = scenes[index] as StoryScene | undefined;
  const atEnd = !scene;
  const hasAudio = !!scene?.audioUrl;

  const select = (target: number, keepPlaying: boolean) => {
    clearTimeout(turn.current);
    const play = keepPlaying && !!scenes[target]?.audioUrl;
    setIndex(target);
    setPlaying(play);
    setStarted(play);
    setFinished(false);
    setWord(null);
    setProblem(null);
    setRun(r => r + 1);
  };

  const scrollTo = useCallback(
    (target: number, animated: boolean) => {
      scrollingTo.current = target;
      pager.current?.scrollTo({ x: target * width, animated });
    },
    [width],
  );

  const go = (target: number, keepPlaying: boolean) => {
    if (target < 0 || target > scenes.length) return;
    select(target, keepPlaying);
    scrollTo(target, !reducedMotion);
  };

  // Ekran dönünce aynı sahnede kal
  const indexRef = useRef(index);
  useEffect(() => {
    indexRef.current = index;
  });
  useEffect(() => {
    if (indexRef.current > 0) scrollTo(indexRef.current, false);
  }, [scrollTo]);

  const onScroll = ({
    nativeEvent,
  }: NativeSyntheticEvent<NativeScrollEvent>) => {
    const x = nativeEvent.contentOffset.x;
    if (scrollingTo.current !== null) {
      if (Math.abs(x - scrollingTo.current * width) < 2)
        scrollingTo.current = null;
      return;
    }
    const page = Math.min(scenes.length, Math.max(0, Math.round(x / width)));
    if (page !== index) select(page, playing);
  };
  const releaseScroll = () => {
    scrollingTo.current = null;
  };

  const togglePlay = () => {
    clearTimeout(turn.current);
    setProblem(null);
    if (playing) {
      setPlaying(false);
      return;
    }
    if (finished) {
      setFinished(false);
      setWord(null);
      setRun(r => r + 1);
    }
    setStarted(true);
    setPlaying(true);
  };

  const onProgress = (ratio: number) => {
    if (!scene || !playing) return;
    const now = wordAt(scene.text, ratio);
    setWord(prev => (prev?.start === now?.start ? prev : now));
  };

  const onEnd = () => {
    setPlaying(false);
    setFinished(true);
    setWord(null);
    if (auto)
      turn.current = setTimeout(() => go(index + 1, true), TURN_DELAY_MS);
  };

  const onPlayerError = useCallback(() => {
    setPlaying(false);
    setStarted(false);
    setWord(null);
    setProblem('Ses çalınamadı. Bağlantınızı kontrol edip yeniden deneyin.');
  }, []);

  const request = async (action: (id: number) => Promise<unknown>) => {
    setProblem(null);
    try {
      await action(story.id);
      reload();
    } catch (e) {
      setProblem(errorMessage(e));
    }
  };

  const openDialog = (kind: 'save' | 'discard') => {
    setPlaying(false);
    clearTimeout(turn.current);
    setDialog(kind);
  };

  return (
    <View style={[styles.root, { paddingTop: insets.top }]}>
      <View style={styles.top}>
        <IconButton label="Masalı kapat" onPress={() => navigation.goBack()}>
          <X size={24} color={colors.ink} />
        </IconButton>
        <View style={styles.heading}>
          <Text
            style={styles.title}
            numberOfLines={1}
            accessibilityRole="header"
          >
            {story.title}
          </Text>
          <Text style={styles.counter} accessibilityLiveRegion="polite">
            {atEnd ? 'Masalın sonu' : `Sahne ${index + 1} / ${scenes.length}`}
          </Text>
        </View>
        {story.saved ? (
          <View
            style={styles.icon}
            accessible
            accessibilityRole="image"
            accessibilityLabel="Bu masal kaydedildi"
          >
            <CircleCheck size={24} color={colors.success} />
          </View>
        ) : (
          <IconButton label="Masalı kaydet" onPress={() => openDialog('save')}>
            <BookHeart size={24} color={colors.ink} />
          </IconButton>
        )}
      </View>

      <ScrollView
        ref={pager}
        horizontal
        pagingEnabled
        showsHorizontalScrollIndicator={false}
        scrollEventThrottle={16}
        onScroll={onScroll}
        onScrollBeginDrag={releaseScroll}
        onTouchStart={releaseScroll}
        onMomentumScrollEnd={releaseScroll}
        onLayout={e => setPageHeight(e.nativeEvent.layout.height)}
        style={styles.pager}
      >
        {scenes.map((s, i) => (
          <Page
            key={s.sceneNumber}
            width={width}
            height={pageHeight}
            current={i === index}
          >
            <ScenePage
              scene={s}
              wide={wide}
              near={Math.abs(i - index) <= 1}
              preparing={images.status === 'PREPARING'}
              word={i === index ? word : null}
            />
          </Page>
        ))}
        <Page width={width} height={pageHeight} current={atEnd}>
          <ScrollView contentContainerStyle={styles.end}>
            <BookHeart size={40} color={colors.accent} />
            <Text style={styles.endText}>Gökten üç elma düştü.</Text>
            <View style={styles.endActions}>
              {story.saved ? (
                <Button
                  title="Yeni bir masal"
                  onPress={() => navigation.replace('CreateStory')}
                />
              ) : (
                <>
                  <Button
                    title="Bu masalı kaydet"
                    onPress={() => openDialog('save')}
                  />
                  <Button
                    variant="secondary"
                    title="Kaydetme"
                    onPress={() => openDialog('discard')}
                  />
                </>
              )}
              <Button
                variant="text"
                title="Başa dön"
                onPress={() => go(0, false)}
              />
            </View>
            {images.ready > 0 || audio.ready > 0 ? (
              <Text style={styles.credit}>
                {[
                  images.ready > 0 ? 'Resimler yapay zekâ ile çizildi.' : null,
                  audio.ready > 0
                    ? 'Seslendirme yapay zekâ ile yapıldı.'
                    : null,
                ]
                  .filter(Boolean)
                  .join(' ')}
              </Text>
            ) : null}
          </ScrollView>
        </Page>
      </ScrollView>

      <View style={[styles.bar, { paddingBottom: insets.bottom + spacing.xs }]}>
        <View style={[styles.barContent, compact && styles.barCompact]}>
          <FormError message={problem} />
          <MediaNote
            progress={audio}
            preparing={`Masal seslendiriliyor: ${audio.ready} / ${audio.total} sahne hazır`}
            failed={
              audio.status === 'NONE'
                ? 'Ses henüz hazırlanmadı'
                : 'Bazı sahnelerin sesi hazırlanamadı'
            }
            action={
              audio.status === 'NONE' ? 'Sesi hazırla' : 'Sesi yeniden hazırla'
            }
            onPress={() => request(requestAudio)}
          />
          <MediaNote
            progress={images}
            preparing={`Resimler çiziliyor: ${images.ready} / ${images.total} sahne hazır`}
            failed={
              images.status === 'NONE'
                ? 'Resimler henüz çizilmedi'
                : 'Bazı resimler çizilemedi'
            }
            action={
              images.status === 'NONE'
                ? 'Resimleri çiz'
                : 'Resimleri yeniden çiz'
            }
            onPress={() => request(requestImages)}
          />
          {compact ? null : (
            <View
              style={styles.dots}
              importantForAccessibility="no-hide-descendants"
              accessibilityElementsHidden
            >
              {scenes.map((s, i) => (
                <View
                  key={s.sceneNumber}
                  style={[styles.dot, i === index && styles.dotCurrent]}
                />
              ))}
            </View>
          )}
          <View style={styles.controls}>
            <IconButton
              label="Önceki sahne"
              disabled={index === 0}
              onPress={() => go(index - 1, playing)}
            >
              <ChevronLeft size={28} color={colors.ink} />
            </IconButton>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={
                playing
                  ? 'Duraklat'
                  : hasAudio || atEnd
                  ? 'Bu sahneyi dinle'
                  : 'Bu sahnenin sesi henüz hazır değil'
              }
              accessibilityState={{ disabled: !hasAudio }}
              disabled={!hasAudio}
              onPress={togglePlay}
              style={({ pressed }) => [
                styles.play,
                pressed && styles.playPressed,
                !hasAudio && styles.off,
              ]}
            >
              {playing ? (
                <Pause
                  size={28}
                  color={colors.onAccent}
                  fill={colors.onAccent}
                />
              ) : (
                <Play
                  size={28}
                  color={colors.onAccent}
                  fill={colors.onAccent}
                />
              )}
            </Pressable>
            <IconButton
              label={
                index === scenes.length - 1 ? 'Masalın sonu' : 'Sonraki sahne'
              }
              disabled={atEnd}
              onPress={() => go(index + 1, playing)}
            >
              <ChevronRight size={28} color={colors.ink} />
            </IconButton>
          </View>
          {audio.ready > 0 ? (
            <View style={compact && styles.autoCompact}>
              <Checkbox checked={auto} onChange={setAuto}>
                Kendiliğinden çevir
              </Checkbox>
            </View>
          ) : null}
        </View>
      </View>

      {scene?.audioUrl && started ? (
        <ScenePlayer
          key={`${index}-${run}`}
          path={scene.audioUrl}
          paused={!playing}
          onProgress={onProgress}
          onEnd={onEnd}
          onError={onPlayerError}
        />
      ) : null}

      {dialog === 'save' ? (
        <SaveDialog
          detail={detail}
          onClose={() => setDialog(null)}
          onSaved={() => {
            setDialog(null);
            reload();
          }}
        />
      ) : null}
      {dialog === 'discard' ? (
        <DiscardDialog
          storyId={story.id}
          onClose={() => setDialog(null)}
          onDiscarded={() => {
            setDialog(null);
            navigation.goBack();
          }}
        />
      ) : null}
    </View>
  );
}

/** Ekranda olmayan sayfalar ekran okuyucuya kapalıdır. */
function Page({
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
};

const ScenePage = memo(
  ({ scene, wide, near, preparing, word }: ScenePageProps) => {
    const { text } = scene;
    return (
      <View style={[styles.scene, wide && styles.sceneWide]}>
        <View style={[styles.art, wide && styles.artWide]}>
          <AuthImage
            path={near ? scene.imageUrl : null}
            label={`Sahne ${scene.sceneNumber} resmi`}
            fallback={
              <Text style={styles.artNote}>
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
          <Text style={styles.text}>
            {word ? (
              <>
                {text.slice(0, word.start)}
                <Text style={styles.word}>
                  {text.slice(word.start, word.end)}
                </Text>
                <Text style={styles.unread}>{text.slice(word.end)}</Text>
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
};

/** Ses ya da resimler hazır değilken durum ve yeniden deneme; hepsi hazırsa görünmez. */
function MediaNote({
  progress,
  preparing,
  failed,
  action,
  onPress,
}: MediaNoteProps) {
  const [busy, setBusy] = useState(false);
  if (progress.status === 'READY') return null;
  const retry = canRequest(progress);
  return (
    <View style={styles.note}>
      <Text style={styles.noteText} accessibilityLiveRegion="polite">
        {retry ? failed : preparing}
      </Text>
      {retry ? (
        <Button
          variant="text"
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

type SaveProps = {
  detail: StoryDetail;
  onClose: () => void;
  onSaved: () => void;
};

function SaveDialog({ detail: { story }, onClose, onSaved }: SaveProps) {
  const [title, setTitle] = useState(story.title);
  const [busy, setBusy] = useState(false);
  const [titleError, setTitleError] = useState<string>();
  const [error, setError] = useState<string | null>(null);

  const save = async () => {
    if (!title.trim()) {
      setTitleError('Masalın adını yazın');
      return;
    }
    setBusy(true);
    setError(null);
    setTitleError(undefined);
    try {
      await saveStory(story.id, title.trim());
      onSaved();
    } catch (e) {
      const field = e instanceof ApiError ? e.fieldErrors.title : undefined;
      if (field) setTitleError(field);
      else setError(errorMessage(e));
      setBusy(false);
    }
  };

  return (
    <ConfirmDialog
      visible
      variant="primary"
      title="Masalı kaydet"
      text="İsterseniz masalın adını değiştirin."
      confirmLabel="Kaydet"
      loading={busy}
      error={error}
      onConfirm={save}
      onCancel={onClose}
    >
      <TextField
        label="Masalın adı"
        value={title}
        onChangeText={setTitle}
        maxLength={STORY_TITLE_MAX}
        error={titleError}
        returnKeyType="done"
      />
    </ConfirmDialog>
  );
}

type DiscardProps = {
  storyId: number;
  onClose: () => void;
  onDiscarded: () => void;
};

function DiscardDialog({ storyId, onClose, onDiscarded }: DiscardProps) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const discard = async () => {
    setBusy(true);
    setError(null);
    try {
      await discardStory(storyId);
      onDiscarded();
    } catch (e) {
      setError(errorMessage(e));
      setBusy(false);
    }
  };

  return (
    <ConfirmDialog
      visible
      title="Masal silinsin mi?"
      text="Masal, resimleri ve sesiyle birlikte kalıcı olarak silinir. Harcanan kredi iade edilmez."
      confirmLabel="Masalı sil"
      loading={busy}
      error={error}
      onConfirm={discard}
      onCancel={onClose}
    />
  );
}

type IconButtonProps = {
  label: string;
  onPress: () => void;
  disabled?: boolean;
  children: ReactNode;
};

function IconButton({
  label,
  onPress,
  disabled = false,
  children,
}: IconButtonProps) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ disabled }}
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
  root: { flex: 1, minHeight: 0, backgroundColor: colors.background },
  center: { justifyContent: 'center' },
  actions: { gap: spacing.sm },
  top: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: spacing.xs,
    paddingVertical: spacing.xxs,
  },
  heading: { flex: 1, alignItems: 'center' },
  title: { ...type.bodyStrong, color: colors.ink },
  counter: { ...type.caption, color: colors.inkMuted },
  icon: {
    width: touch.min,
    height: touch.min,
    borderRadius: touch.min / 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  iconPressed: { backgroundColor: colors.surfaceMuted },
  off: { opacity: 0.35 },
  pager: { flex: 1, minHeight: 0 },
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
  end: {
    flexGrow: 1,
    alignItems: 'center',
    justifyContent: 'center',
    padding: spacing.lg,
    gap: spacing.md,
  },
  endText: { ...type.title, color: colors.ink, textAlign: 'center' },
  endActions: { width: '100%', maxWidth: 420, gap: spacing.sm },
  credit: { ...type.caption, color: colors.inkMuted, textAlign: 'center' },
  bar: {
    paddingTop: spacing.sm,
    paddingHorizontal: spacing.lg,
    borderTopWidth: 1,
    borderTopColor: colors.hairline,
    backgroundColor: colors.surface,
  },
  barContent: {
    width: '100%',
    maxWidth: 640,
    alignSelf: 'center',
    gap: spacing.xs,
  },
  barCompact: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  autoCompact: { width: 200 },
  note: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  noteText: { ...type.caption, color: colors.inkMuted },
  dots: { flexDirection: 'row', justifyContent: 'center', gap: spacing.xs },
  dot: { width: 8, height: 8, borderRadius: 4, backgroundColor: colors.border },
  dotCurrent: { width: 20, backgroundColor: colors.ink },
  controls: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.lg,
  },
  play: {
    width: 64,
    height: 64,
    borderRadius: 32,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colors.accent,
  },
  playPressed: { backgroundColor: colors.accentPressed },
});
