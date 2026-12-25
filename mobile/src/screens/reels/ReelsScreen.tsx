import { memo, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
  type NativeScrollEvent,
  type NativeSyntheticEvent,
} from 'react-native';
import { useFocusEffect, useNavigation } from '@react-navigation/native';
import type { NativeStackNavigationProp } from '@react-navigation/native-stack';
import {
  BookOpen,
  ChevronLeft,
  ChevronRight,
  Clapperboard,
  Flag,
  Heart,
  LockKeyhole,
  Pause,
  Play,
  Sparkles,
} from 'lucide-react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { getAccount } from '../../api/account';
import { ApiError, errorMessage } from '../../api/client';
import {
  listReels,
  REELS_PAGE_SIZE,
  setReelLiked,
  type Reel,
} from '../../api/reels';
import AuthImage from '../../components/AuthImage';
import { useBottomNavHeight } from '../../components/BottomNav';
import Button from '../../components/Button';
import ScenePlayer from '../../media/ScenePlayer';
import type { RootStackParamList } from '../../navigation/types';
import { colors, night, radius, spacing, touch, type } from '../../theme';
import { ReportDialog } from '../stories/ReaderDialogs';
import AdPage, { STORIES_PER_AD } from './AdPage';

type Nav = NativeStackNavigationProp<RootStackParamList>;
type Page = { key: string; reel: Reel | null };

/** Masalların arasına reklam sayfaları koyar; akış reklamla bitmez. */
function withAds(reels: Reel[], ads: boolean): Page[] {
  return reels.flatMap((reel, i) => {
    const page: Page = { key: String(reel.id), reel };
    return ads && i > 0 && i % STORIES_PER_AD === 0
      ? [{ key: `reklam-${i}`, reel: null }, page]
      : [page];
  });
}

/**
 * Keşfet (Reels): diğer ailelerin paylaştığı, ekibimizin onayladığı masallar. Dikey kaydırınca sonraki masal,
 * yatay oklarla sahneler gezilir. Yalnızca planı olan ailelere açıktır (sunucu denetler);
 * Gelişmiş Paket dışında masalların arasına reklam girer. Koyu zemin, masalı öne çıkarır ve gece okumasına uygundur.
 */
export default function ReelsScreen() {
  const navigation = useNavigation<Nav>();
  const insets = useSafeAreaInsets();
  const navHeight = useBottomNavHeight();
  const [reels, setReels] = useState<Reel[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  /** Paket yoksa sunucunun açıklaması; akış yerine kilit ekranı gösterilir. */
  const [locked, setLocked] = useState<string | null>(null);
  const isLocked = useRef(false);
  const [ads, setAds] = useState(true);
  const pages = useMemo(() => withAds(reels ?? [], ads), [reels, ads]);
  const [page, setPage] = useState(0);
  const [done, setDone] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const [height, setHeight] = useState(0);
  const [active, setActive] = useState(0);
  const [focused, setFocused] = useState(true);
  const [reporting, setReporting] = useState<number | null>(null);

  const loadFirst = useCallback(async () => {
    try {
      const [first, showAds] = await Promise.all([
        listReels(0),
        getAccount().then(
          a => a.discoverAds,
          () => true,
        ),
      ]);
      setReels(first);
      setAds(showAds);
      setPage(0);
      setDone(first.length < REELS_PAGE_SIZE);
      setError(null);
      setLocked(null);
      isLocked.current = false;
    } catch (e) {
      if (e instanceof ApiError && e.code === 'PLAN_REQUIRED') {
        setLocked(e.message);
        isLocked.current = true;
      } else {
        setError(errorMessage(e));
      }
    }
  }, []);

  useEffect(() => {
    loadFirst();
  }, [loadFirst]);

  // Başka sekmeye geçince ses durur; kilitliyse dönüşte yeniden bakılır (bu arada paket alınmış olabilir)
  useFocusEffect(
    useCallback(() => {
      setFocused(true);
      if (isLocked.current) loadFirst();
      return () => setFocused(false);
    }, [loadFirst]),
  );

  const loadMore = async () => {
    if (done || loadingMore || !reels) return;
    setLoadingMore(true);
    try {
      const next = await listReels(page + 1);
      setReels(r => [
        ...(r ?? []),
        ...next.filter(n => !(r ?? []).some(x => x.id === n.id)),
      ]);
      setPage(p => p + 1);
      setDone(next.length < REELS_PAGE_SIZE);
    } catch {
      // sessiz: kullanıcı yeniden kaydırınca tekrar denenir
    } finally {
      setLoadingMore(false);
    }
  };

  const refresh = async () => {
    setRefreshing(true);
    await loadFirst();
    setActive(0);
    setRefreshing(false);
  };

  const onScroll = (e: NativeSyntheticEvent<NativeScrollEvent>) => {
    if (!height) return;
    const i = Math.round(e.nativeEvent.contentOffset.y / height);
    if (i !== active) setActive(i);
  };

  const update = useCallback((id: number, changes: Partial<Reel>) => {
    setReels(r => r?.map(x => (x.id === id ? { ...x, ...changes } : x)) ?? r);
  }, []);

  const createLike = useCallback(
    (reel: Reel) => navigation.navigate('CreateStory', { recipe: reel.recipe }),
    [navigation],
  );

  const body =
    locked !== null ? (
      <Centered>
        <LockKeyhole size={36} color={colors.accentSoft} />
        <Text style={styles.emptyTitle}>Keşfet, paket alan ailelere açık</Text>
        <Text style={styles.emptyText}>{locked}</Text>
        <Button
          title="Paketleri gör"
          onPress={() => navigation.navigate('Credits')}
        />
      </Centered>
    ) : reels === null ? (
      error ? (
        <Centered>
          <Text style={styles.emptyTitle}>Keşfet yüklenemedi</Text>
          <Text style={styles.emptyText}>{error}</Text>
          <Button title="Tekrar dene" onPress={refresh} loading={refreshing} />
        </Centered>
      ) : (
        <Centered>
          <ActivityIndicator
            size="large"
            color={colors.accentSoft}
            accessibilityLabel="Masallar yükleniyor"
          />
        </Centered>
      )
    ) : reels.length === 0 ? (
      <Centered>
        <Clapperboard size={36} color={colors.accentSoft} />
        <Text style={styles.emptyTitle}>Henüz paylaşılan masal yok</Text>
        <Text style={styles.emptyText}>
          Bir masalınızı açıp üstteki paylaş düğmesine dokunun; ekibimiz
          onaylayınca burada diğer ailelere görünür.
        </Text>
        <Button
          variant="secondary"
          inverse
          title="Masallarıma git"
          onPress={() => navigation.navigate('Tabs', { screen: 'Stories' })}
        />
      </Centered>
    ) : height > 0 ? (
      <FlatList
        data={pages}
        keyExtractor={p => p.key}
        pagingEnabled
        showsVerticalScrollIndicator={false}
        decelerationRate="fast"
        snapToInterval={height}
        onScroll={onScroll}
        scrollEventThrottle={32}
        onEndReached={loadMore}
        onEndReachedThreshold={1.5}
        windowSize={3}
        initialNumToRender={2}
        maxToRenderPerBatch={2}
        getItemLayout={(_, i) => ({
          length: height,
          offset: height * i,
          index: i,
        })}
        refreshControl={
          <RefreshControl
            refreshing={refreshing}
            onRefresh={refresh}
            tintColor={colors.accentSoft}
            colors={[colors.accent]}
          />
        }
        renderItem={({ item, index }) =>
          item.reel ? (
            <ReelPage
              reel={item.reel}
              height={height}
              active={focused && index === active}
              near={Math.abs(index - active) <= 1}
              onChange={update}
              onCreate={createLike}
              onReport={setReporting}
            />
          ) : (
            <AdPage
              height={height}
              onPackages={() => navigation.navigate('Credits')}
            />
          )
        }
        ListFooterComponent={
          loadingMore ? (
            <ActivityIndicator color={colors.accentSoft} style={styles.more} />
          ) : undefined
        }
      />
    ) : null;

  return (
    <View
      style={[
        styles.root,
        { paddingTop: insets.top, paddingBottom: navHeight },
      ]}
    >
      <View style={styles.header}>
        <Text style={styles.headerTitle} accessibilityRole="header">
          Keşfet
        </Text>
        <Text style={styles.headerSub}>Diğer ailelerin masalları</Text>
      </View>
      <View
        style={styles.feed}
        onLayout={e => setHeight(Math.floor(e.nativeEvent.layout.height))}
      >
        {body}
      </View>
      {reporting !== null ? (
        <ReportDialog storyId={reporting} onClose={() => setReporting(null)} />
      ) : null}
    </View>
  );
}

function Centered({ children }: { children: React.ReactNode }) {
  return <View style={styles.centered}>{children}</View>;
}

type ReelPageProps = {
  reel: Reel;
  height: number;
  /** Ekrandaki masal: yalnızca onun sesi çalar. */
  active: boolean;
  near: boolean;
  onChange: (id: number, changes: Partial<Reel>) => void;
  onCreate: (reel: Reel) => void;
  onReport: (id: number) => void;
};

const ReelPage = memo(
  ({
    reel,
    height,
    active,
    near,
    onChange,
    onCreate,
    onReport,
  }: ReelPageProps) => {
    const [scene, setScene] = useState(0);
    const [playing, setPlaying] = useState(false);
    const [run, setRun] = useState(0);
    const [busy, setBusy] = useState(false);
    const current = reel.scenes[scene];
    const last = reel.scenes.length - 1;
    const turn = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
    useEffect(() => () => clearTimeout(turn.current), []);

    // Ekrandan çıkınca ses durur
    useEffect(() => {
      if (!active) setPlaying(false);
    }, [active]);

    const go = (i: number, keepPlaying = playing) => {
      clearTimeout(turn.current);
      const target = Math.max(0, Math.min(last, i));
      setScene(target);
      setPlaying(keepPlaying && !!reel.scenes[target]?.audioUrl);
      setRun(r => r + 1);
    };

    const like = async () => {
      if (busy) return;
      const on = !reel.liked;
      onChange(reel.id, { liked: on, likes: reel.likes + (on ? 1 : -1) });
      setBusy(true);
      try {
        const r = await setReelLiked(reel.id, on);
        onChange(reel.id, { liked: r.liked, likes: r.likes });
      } catch {
        onChange(reel.id, { liked: !on, likes: reel.likes }); // geri al
      } finally {
        setBusy(false);
      }
    };

    const meta = [reel.heroName, reel.locationName, reel.theme].join(' · ');

    return (
      <View style={[styles.page, { height }]}>
        <View style={styles.art}>
          <AuthImage
            path={near ? current?.imageUrl ?? null : null}
            label={`${reel.title}, sahne ${scene + 1} resmi`}
            fallback={<BookOpen size={36} color={night.inkMuted} />}
          />
          <View
            style={styles.dots}
            importantForAccessibility="no-hide-descendants"
          >
            {reel.scenes.map((s, i) => (
              <View
                key={s.sceneNumber}
                style={[styles.dot, i === scene && styles.dotOn]}
              />
            ))}
          </View>
        </View>

        <View style={styles.info}>
          <Text style={styles.title} numberOfLines={2}>
            {reel.title}
          </Text>
          <Text style={styles.meta} numberOfLines={1}>
            {meta}
          </Text>
          <ScrollView style={styles.textBox} nestedScrollEnabled>
            <Text style={styles.text}>{current?.text}</Text>
          </ScrollView>
        </View>

        <View style={styles.controls}>
          <RoundButton
            label="Önceki sahne"
            disabled={scene === 0}
            onPress={() => go(scene - 1)}
          >
            <ChevronLeft size={26} color={night.ink} />
          </RoundButton>
          {current?.audioUrl ? (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={playing ? 'Duraklat' : 'Bu sahneyi dinle'}
              onPress={() => setPlaying(p => !p)}
              style={({ pressed }) => [
                styles.play,
                pressed && styles.playPressed,
              ]}
            >
              {playing ? (
                <Pause
                  size={24}
                  color={colors.onAccent}
                  fill={colors.onAccent}
                />
              ) : (
                <Play
                  size={24}
                  color={colors.onAccent}
                  fill={colors.onAccent}
                />
              )}
            </Pressable>
          ) : (
            <Text style={styles.counter}>
              Sahne {scene + 1} / {reel.scenes.length}
            </Text>
          )}
          <RoundButton
            label="Sonraki sahne"
            disabled={scene === last}
            onPress={() => go(scene + 1)}
          >
            <ChevronRight size={26} color={night.ink} />
          </RoundButton>
        </View>

        <View style={styles.actions}>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={reel.liked ? 'Beğeniyi geri al' : 'Beğen'}
            accessibilityState={{ selected: reel.liked }}
            accessibilityValue={{ text: `${reel.likes} beğeni` }}
            onPress={like}
            style={({ pressed }) => [
              styles.action,
              pressed && styles.actionPressed,
            ]}
          >
            <Heart
              size={22}
              color={reel.liked ? colors.accent : night.ink}
              fill={reel.liked ? colors.accent : 'transparent'}
            />
            <Text style={styles.actionText}>{reel.likes}</Text>
          </Pressable>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Ben de oluşturayım"
            accessibilityHint="Aynı kahraman, mekân ve temayla kendi çocuğunuz için masal sihirbazını açar"
            onPress={() => onCreate(reel)}
            style={({ pressed }) => [
              styles.action,
              styles.actionWide,
              pressed && styles.actionPressed,
            ]}
          >
            <Sparkles size={20} color={colors.accentSoft} />
            <Text style={styles.actionText}>Ben de oluşturayım</Text>
          </Pressable>
          {reel.mine ? null : (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Bu masalı bildir"
              onPress={() => onReport(reel.id)}
              style={({ pressed }) => [
                styles.action,
                pressed && styles.actionPressed,
              ]}
            >
              <Flag size={20} color={night.inkMuted} />
            </Pressable>
          )}
        </View>

        {active && playing && current?.audioUrl ? (
          <ScenePlayer
            key={`${reel.id}-${scene}-${run}`}
            path={current.audioUrl}
            paused={!playing}
            onProgress={() => {}}
            onEnd={() => {
              if (scene < last)
                turn.current = setTimeout(() => go(scene + 1, true), 700);
              else setPlaying(false);
            }}
            onError={() => setPlaying(false)}
          />
        ) : null}
      </View>
    );
  },
);
ReelPage.displayName = 'ReelPage';

function RoundButton({
  label,
  disabled,
  onPress,
  children,
}: {
  label: string;
  disabled: boolean;
  onPress: () => void;
  children: React.ReactNode;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      style={({ pressed }) => [
        styles.round,
        pressed && styles.actionPressed,
        disabled && styles.off,
      ]}
    >
      {children}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, backgroundColor: night.background },
  header: {
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.sm,
    paddingBottom: spacing.xs,
  },
  headerTitle: { ...type.title, color: night.ink },
  headerSub: { ...type.caption, color: night.inkMuted },
  feed: { flex: 1, minHeight: 0 },
  centered: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    padding: spacing.xl,
    gap: spacing.md,
  },
  emptyTitle: { ...type.heading, color: night.ink, textAlign: 'center' },
  emptyText: { ...type.body, color: night.inkMuted, textAlign: 'center' },
  more: { marginVertical: spacing.lg },
  page: {
    width: '100%',
    maxWidth: 640,
    alignSelf: 'center',
    paddingHorizontal: spacing.lg,
    paddingTop: spacing.xs,
    paddingBottom: spacing.xl, // alt çubuğun kubbesi için pay
    gap: spacing.sm,
  },
  art: {
    flexShrink: 1,
    width: '100%',
    aspectRatio: 4 / 3,
    maxHeight: '45%',
    borderRadius: radius.lg,
    overflow: 'hidden',
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: night.surface,
  },
  dots: {
    position: 'absolute',
    bottom: spacing.xs,
    flexDirection: 'row',
    gap: spacing.xxs,
  },
  dot: {
    width: 6,
    height: 6,
    borderRadius: 3,
    backgroundColor: 'rgba(255,255,255,0.45)',
  },
  dotOn: { width: 16, backgroundColor: '#ffffff' },
  info: { flex: 1, minHeight: 0, gap: spacing.xxs },
  title: { ...type.heading, color: night.ink },
  meta: { ...type.caption, color: colors.accentSoft },
  textBox: { flex: 1, minHeight: 0, marginTop: spacing.xxs },
  text: { ...type.body, fontSize: 18, lineHeight: 28, color: night.ink },
  controls: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.lg,
  },
  counter: {
    ...type.label,
    color: night.inkMuted,
    minWidth: 96,
    textAlign: 'center',
  },
  round: {
    width: touch.min,
    height: touch.min,
    borderRadius: touch.min / 2,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: night.surface,
  },
  off: { opacity: 0.35 },
  play: {
    width: 56,
    height: 56,
    borderRadius: 28,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colors.accent,
  },
  playPressed: { backgroundColor: colors.accentPressed },
  actions: { flexDirection: 'row', gap: spacing.xs },
  action: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    minHeight: touch.min,
    minWidth: touch.min,
    paddingHorizontal: spacing.md,
    borderRadius: radius.pill,
    backgroundColor: night.surface,
    borderWidth: 1,
    borderColor: night.hairline,
  },
  actionWide: { flex: 1 },
  actionPressed: { opacity: 0.7 },
  actionText: { ...type.label, color: night.ink },
});
