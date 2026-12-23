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
  Flag,
  Heart,
  MoonStar,
  Pause,
  Play,
  Share2,
  X,
} from 'lucide-react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { ApiError, errorMessage } from '../../api/client';
import {
  discardStory,
  setFavorite,
  setShared,
  renameStory,
  REPORT_NOTE_MAX,
  REPORT_REASONS,
  reportStory,
  requestAudio,
  requestImages,
  saveStory,
  STORY_TITLE_MAX,
  type MediaProgress,
  type ReportReason,
  type StoryDetail,
  type StoryScene,
} from '../../api/stories';
import AuthImage from '../../components/AuthImage';
import Button from '../../components/Button';
import Checkbox from '../../components/Checkbox';
import ChoiceChips from '../../components/ChoiceChips';
import ConfirmDialog from '../../components/ConfirmDialog';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import TextField from '../../components/TextField';
import { useReducedMotion } from '../../hooks/useReducedMotion';
import ScenePlayer from '../../media/ScenePlayer';
import type { RootStackParamList } from '../../navigation/types';
import {
  colors,
  night as nightColors,
  radius,
  spacing,
  touch,
  type,
} from '../../theme';
import { wordAt, type WordRange } from './reading';
import { isPending, useStory } from './useStory';

type Props = NativeStackScreenProps<RootStackParamList, 'StoryReader'>;

/** Okuma ayarları uygulama açık kaldıkça masaldan masala korunur. */
const readerPrefs = { night: false, sleepMinutes: 0 };
const SLEEP_OPTIONS = [
  { value: 0, label: 'Kapalı' },
  { value: 10, label: '10 dk' },
  { value: 20, label: '20 dk' },
  { value: 30, label: '30 dk' },
] as const;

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
  const [dialog, setDialog] = useState<
    'save' | 'discard' | 'report' | 'settings' | 'share' | 'unshare' | null
  >(null);
  const [shareBusy, setShareBusy] = useState(false);
  const [shareError, setShareError] = useState<string | null>(null);
  const shareStatus = story.shareStatus ?? 'NONE';
  const changeShare = async (on: boolean) => {
    setShareBusy(true);
    setShareError(null);
    try {
      // Kaydedilmemiş masal paylaşılamaz: önce mevcut adıyla kütüphaneye kaydedilir
      if (on && !story.saved) await saveStory(story.id, story.title);
      await setShared(story.id, on);
      setDialog(null);
      reload();
    } catch (e) {
      setShareError(errorMessage(e));
    } finally {
      setShareBusy(false);
    }
  };
  const [night, setNight] = useState(readerPrefs.night);
  const [sleepMinutes, setSleepMinutes] = useState(readerPrefs.sleepMinutes);
  const [sleepUntil, setSleepUntil] = useState<number | null>(null);
  const [slept, setSlept] = useState(false);
  const [favorite, setFavoriteState] = useState(!!story.favorite);
  const [favoriteBusy, setFavoriteBusy] = useState(false);
  const fg = night ? nightColors.ink : colors.ink;
  const fgMuted = night ? nightColors.inkMuted : colors.inkMuted;
  useEffect(() => setFavoriteState(!!story.favorite), [story.favorite]);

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

  // Uyku zamanlayıcısı: süre dolunca ses durur, sayfa çevrilmez
  useEffect(() => {
    if (sleepUntil === null) return;
    const t = setTimeout(() => {
      clearTimeout(turn.current);
      setPlaying(false);
      setSleepUntil(null);
      setSlept(true);
    }, Math.max(0, sleepUntil - Date.now()));
    return () => clearTimeout(t);
  }, [sleepUntil]);

  const toggleFavorite = async () => {
    if (favoriteBusy) return;
    const next = !favorite;
    setFavoriteState(next); // hemen göster, olmazsa geri al
    setFavoriteBusy(true);
    try {
      await setFavorite(story.id, next);
    } catch (e) {
      setFavoriteState(!next);
      setProblem(errorMessage(e));
    } finally {
      setFavoriteBusy(false);
    }
  };

  const togglePlay = () => {
    clearTimeout(turn.current);
    setProblem(null);
    if (!playing) {
      setSlept(false);
      // Zamanlayıcı ilk dinlemeyle başlar
      if (sleepMinutes > 0 && sleepUntil === null)
        setSleepUntil(Date.now() + sleepMinutes * 60_000);
    }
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

  const openDialog = (
    kind: 'save' | 'discard' | 'report' | 'settings' | 'share' | 'unshare',
  ) => {
    setPlaying(false);
    clearTimeout(turn.current);
    setDialog(kind);
  };

  return (
    <View
      style={[
        styles.root,
        night && styles.rootNight,
        { paddingTop: insets.top },
      ]}
    >
      <View style={styles.top}>
        <IconButton label="Masalı kapat" onPress={() => navigation.goBack()}>
          <X size={24} color={fg} />
        </IconButton>
        <View style={styles.heading}>
          <Text
            style={[styles.title, { color: fg }]}
            numberOfLines={1}
            accessibilityRole="header"
          >
            {story.title}
          </Text>
          <Text
            style={[styles.counter, { color: fgMuted }]}
            accessibilityLiveRegion="polite"
          >
            {atEnd ? 'Masalın sonu' : `Sahne ${index + 1} / ${scenes.length}`}
          </Text>
        </View>
        <IconButton
          label="Okuma ayarları: gece modu ve uyku zamanlayıcısı"
          onPress={() => openDialog('settings')}
        >
          <MoonStar size={22} color={night ? colors.accentSoft : fgMuted} />
        </IconButton>
        {shareStatus !== 'REJECTED' ? (
          <IconButton
            label={
              shareStatus === 'NONE'
                ? "Masalı Keşfet'te paylaş"
                : shareStatus === 'PUBLISHED'
                ? "Keşfet'te yayında; paylaşımı yönet"
                : 'Paylaşım onay bekliyor; paylaşımı yönet'
            }
            selected={shareStatus !== 'NONE'}
            onPress={() =>
              openDialog(shareStatus === 'NONE' ? 'share' : 'unshare')
            }
          >
            <Share2
              size={22}
              color={
                shareStatus === 'NONE'
                  ? fgMuted
                  : night
                  ? colors.accentSoft
                  : colors.accent
              }
            />
          </IconButton>
        ) : null}
        <IconButton
          label="Bu masalı bildir"
          onPress={() => openDialog('report')}
        >
          <Flag size={22} color={fgMuted} />
        </IconButton>
        {story.saved ? (
          <IconButton
            label={favorite ? 'Favorilerden çıkar' : 'Favorilere ekle'}
            selected={favorite}
            onPress={toggleFavorite}
          >
            <Heart
              size={24}
              color={favorite ? colors.accent : fg}
              fill={favorite ? colors.accent : 'transparent'}
            />
          </IconButton>
        ) : (
          <IconButton label="Masalı kaydet" onPress={() => openDialog('save')}>
            <BookHeart size={24} color={fg} />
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
              night={night}
            />
          </Page>
        ))}
        <Page width={width} height={pageHeight} current={atEnd}>
          <ScrollView contentContainerStyle={styles.end}>
            <BookHeart size={40} color={colors.accent} />
            <Text style={[styles.endText, { color: fg }]}>
              Gökten üç elma düştü.
            </Text>
            <View style={styles.endActions}>
              {story.saved ? (
                <>
                  <Button
                    title="Yeni bir masal"
                    onPress={() => navigation.replace('CreateStory')}
                  />
                  {shareStatus === 'NONE' ? (
                    <Button
                      variant="secondary"
                      inverse={night}
                      title="Keşfet'te paylaş"
                      accessibilityHint="Masalı onaydan sonra diğer ailelerle paylaşır"
                      onPress={() => openDialog('share')}
                    />
                  ) : (
                    <View style={styles.shareNote}>
                      <Text
                        style={[styles.shareText, { color: fg }]}
                        accessibilityLiveRegion="polite"
                      >
                        {shareStatus === 'PUBLISHED'
                          ? "Bu masal Keşfet'te yayında."
                          : shareStatus === 'PENDING'
                          ? "Paylaşım onay bekliyor; onaylanınca Keşfet'te görünür."
                          : 'Bu masal paylaşıma uygun bulunmadı.'}
                      </Text>
                      {shareStatus !== 'REJECTED' ? (
                        <Button
                          variant="text"
                          inverse={night}
                          title={
                            shareStatus === 'PUBLISHED'
                              ? 'Paylaşımı kaldır'
                              : 'Paylaşımı geri al'
                          }
                          onPress={() => openDialog('unshare')}
                        />
                      ) : null}
                    </View>
                  )}
                  <Button
                    variant="text"
                    inverse={night}
                    title="Başlığı değiştir"
                    onPress={() => openDialog('save')}
                  />
                </>
              ) : (
                <>
                  <Button
                    title="Bu masalı kaydet"
                    onPress={() => openDialog('save')}
                  />
                  <Button
                    variant="secondary"
                    inverse={night}
                    title="Kaydetme"
                    onPress={() => openDialog('discard')}
                  />
                </>
              )}
              {detail.recipe ? (
                <Button
                  variant="secondary"
                  inverse={night}
                  title="Aynı kahramanlarla yeni masal"
                  accessibilityHint="Bu masalın seçimleriyle sihirbazı açar; isterseniz temayı değiştirebilirsiniz"
                  onPress={() =>
                    navigation.navigate('CreateStory', {
                      recipe: detail.recipe,
                    })
                  }
                />
              ) : null}
              <Button
                variant="text"
                inverse={night}
                title="Başa dön"
                onPress={() => go(0, false)}
              />
            </View>
            {images.ready > 0 || audio.ready > 0 ? (
              <Text style={[styles.credit, { color: fgMuted }]}>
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

      <View
        style={[
          styles.bar,
          night && styles.barNight,
          { paddingBottom: insets.bottom + spacing.xs },
        ]}
      >
        <View style={[styles.barContent, compact && styles.barCompact]}>
          <FormError message={problem} />
          {slept ? (
            <Text
              style={[styles.noteText, { color: fgMuted }]}
              accessibilityLiveRegion="polite"
            >
              Uyku zamanlayıcısı doldu; masal durduruldu. İyi uykular!
            </Text>
          ) : sleepUntil !== null ? (
            <Text style={[styles.noteText, { color: fgMuted }]}>
              Uyku zamanlayıcısı açık: {sleepMinutes} dk sonra ses durur.
            </Text>
          ) : null}
          <MediaNote
            inverse={night}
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
            inverse={night}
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
                  style={[
                    styles.dot,
                    i === index && styles.dotCurrent,
                    night && i === index && styles.dotCurrentNight,
                  ]}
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
              <ChevronLeft size={28} color={fg} />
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
              <ChevronRight size={28} color={fg} />
            </IconButton>
          </View>
          {audio.ready > 0 ? (
            <View style={compact && styles.autoCompact}>
              <Checkbox checked={auto} onChange={setAuto} inverse={night}>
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
      {dialog === 'share' ? (
        <ConfirmDialog
          visible
          variant="primary"
          title="Keşfet'te paylaşılsın mı?"
          text={
            (story.saved ? '' : 'Masal önce kütüphanenize kaydedilir. ') +
            'Masal, ekibimiz onayladıktan sonra Keşfet\'te diğer ailelere görünür. Sizin adınız gösterilmez; çocuğunuzun adı masalda "Minik" olarak yazılır ve adını okuyan seslendirme paylaşılmaz. Paylaşımı istediğiniz zaman kaldırabilirsiniz.'
          }
          confirmLabel="Paylaş"
          loading={shareBusy}
          error={shareError}
          onConfirm={() => changeShare(true)}
          onCancel={() => {
            setShareError(null);
            setDialog(null);
          }}
        />
      ) : null}
      {dialog === 'unshare' ? (
        <ConfirmDialog
          visible
          title={
            shareStatus === 'PUBLISHED'
              ? "Bu masal Keşfet'te yayında"
              : 'Paylaşım onay bekliyor'
          }
          text={
            shareStatus === 'PUBLISHED'
              ? "Diğer aileler bu masalı Keşfet'te okuyabiliyor. Paylaşımı kaldırırsanız masal Keşfet'ten hemen kalkar ve beğenileri silinir; sizin kütüphanenizde kalır."
              : "Ekibimiz onayladığında masal Keşfet'te diğer ailelere görünecek. İsterseniz paylaşım isteğini geri alabilirsiniz."
          }
          confirmLabel={
            shareStatus === 'PUBLISHED' ? 'Paylaşımı kaldır' : 'Geri al'
          }
          loading={shareBusy}
          error={shareError}
          onConfirm={() => changeShare(false)}
          onCancel={() => {
            setShareError(null);
            setDialog(null);
          }}
        />
      ) : null}
      {dialog === 'settings' ? (
        <ConfirmDialog
          visible
          title="Okuma ayarları"
          text="Karanlık odada göz almayan koyu görünüm ve sesi kendiliğinden durduran zamanlayıcı."
          confirmLabel="Tamam"
          cancellable={false}
          onConfirm={() => setDialog(null)}
          onCancel={() => setDialog(null)}
        >
          <Checkbox
            checked={night}
            onChange={on => {
              readerPrefs.night = on;
              setNight(on);
            }}
          >
            Gece modu
          </Checkbox>
          <ChoiceChips
            label="Uyku zamanlayıcısı"
            hint="Süre, sesi başlattığınızda işlemeye başlar."
            options={SLEEP_OPTIONS}
            value={sleepMinutes}
            onChange={m => {
              readerPrefs.sleepMinutes = m;
              setSleepMinutes(m);
              setSlept(false);
              setSleepUntil(m > 0 && playing ? Date.now() + m * 60_000 : null);
            }}
          />
        </ConfirmDialog>
      ) : null}
      {dialog === 'report' ? (
        <ReportDialog storyId={story.id} onClose={() => setDialog(null)} />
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
  night: boolean;
};

const ScenePage = memo(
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

/** Ses ya da resimler hazır değilken durum ve yeniden deneme; hepsi hazırsa görünmez. */
function MediaNote({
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
      if (story.saved) await renameStory(story.id, title.trim());
      else await saveStory(story.id, title.trim());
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
      title={story.saved ? 'Başlığı değiştir' : 'Masalı kaydet'}
      text={
        story.saved
          ? 'Masalın yeni adını yazın.'
          : 'İsterseniz masalın adını değiştirin.'
      }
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

/** Play politikası: yapay zekânın ürettiği içerik uygulama içinden bildirilebilmeli. */
export function ReportDialog({
  storyId,
  onClose,
}: {
  storyId: number;
  onClose: () => void;
}) {
  const [reason, setReason] = useState<ReportReason | null>(null);
  const [note, setNote] = useState('');
  const [reasonError, setReasonError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [sent, setSent] = useState(false);

  const send = async () => {
    if (!reason) {
      setReasonError('Lütfen bir neden seçin');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await reportStory(storyId, reason, note);
      setSent(true);
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };

  if (sent) {
    return (
      <ConfirmDialog
        visible
        variant="primary"
        title="Teşekkürler"
        text="Bildiriminiz ekibimize ulaştı. Masal incelenecek; uygun bulunmazsa kaldırılır."
        confirmLabel="Tamam"
        cancellable={false}
        onConfirm={onClose}
        onCancel={onClose}
      />
    );
  }

  return (
    <ConfirmDialog
      visible
      variant="primary"
      title="Bu masalı bildir"
      text="Masalda çocuğunuza uygun olmayan bir şey mi gördünüz? Ekibimiz inceler."
      confirmLabel="Bildir"
      loading={busy}
      error={error}
      onConfirm={send}
      onCancel={onClose}
    >
      <ChoiceChips
        label="Neden"
        options={REPORT_REASONS}
        value={reason}
        onChange={r => {
          setReason(r);
          setReasonError(undefined);
        }}
        error={reasonError}
      />
      <TextField
        label="Not (isteğe bağlı)"
        value={note}
        onChangeText={setNote}
        maxLength={REPORT_NOTE_MAX}
        multiline
      />
    </ConfirmDialog>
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

function IconButton({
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
  root: { flex: 1, minHeight: 0, backgroundColor: colors.background },
  rootNight: { backgroundColor: nightColors.background },
  shareNote: { alignItems: 'center', gap: spacing.xxs },
  shareText: { ...type.body, textAlign: 'center' },
  barNight: {
    backgroundColor: nightColors.surface,
    borderTopColor: nightColors.hairline,
  },
  artNight: { backgroundColor: nightColors.surface },
  textNight: { color: nightColors.ink },
  mutedNight: { color: nightColors.inkMuted },
  wordNight: { color: nightColors.background },
  dotCurrentNight: { backgroundColor: nightColors.ink },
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
