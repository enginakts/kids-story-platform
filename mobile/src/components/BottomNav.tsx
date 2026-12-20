import { useRef, type ComponentType } from 'react';
import {
  Animated,
  Easing,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  View,
  useWindowDimensions,
} from 'react-native';
import type { BottomTabBarProps } from '@react-navigation/bottom-tabs';
import {
  BookOpen,
  Clapperboard,
  House,
  Plus,
  UserRound,
  type LucideProps,
} from 'lucide-react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Svg, { Path } from 'react-native-svg';
import { useReducedMotion } from '../hooks/useReducedMotion';
import { colors, motion } from '../theme';

/**
 * Alt gezinme çubuğu: iki yanda ikişer sekme, ortada çubuğun üstüne taşan kubbeli "Hikaye oluştur" düğmesi.
 *
 * Çubuk ekranın altına sabitlenir (mutlak konum); ekranlar kayan içeriklerinin altına
 * `useBottomNavHeight()` kadar boşluk bırakır, böylece içerik çubuğun altından kayar ama çubuk yerinde kalır.
 * Bütün ölçüler düğme çapından, düğme çapı ekran genişliğinden türetilir (küçük telefon 56 → tablet 72).
 */

const clamp = (v: number, min: number, max: number) =>
  Math.min(max, Math.max(min, v));

function metrics(width: number, bottomInset: number) {
  const button = Math.round(clamp(width * 0.16, 56, 72)); // orta düğme çapı
  const ring = Math.round(button * 0.08); // düğmeyi çubuktan ayıran halka
  const labelSize = Math.round(clamp(width * 0.0334, 11, 12) * 2) / 2; // 360 dp ve üstünde 12, en dar (320) ekranda 11
  const labelLine = Math.round(labelSize * 1.34);
  // orta düğmenin yuvası: "Hikaye oluştur" yazısı sığacak kadar, yan sekmelere yer bırakacak kadar dar
  const centerSlot = Math.round(clamp(width * 0.27, 88, 120));
  const icon = 24;
  const dip = Math.round(button * 0.1); // düğme merkezinin çubuk çizgisinin altında kalan kısmı
  const gap = Math.round(button * 0.1); // kubbe ile halka arasındaki boşluk
  const rise = Math.round(button / 2 + ring + gap - dip); // kubbenin çubuktan yukarı taşması
  // yan sekmelerin ikonu, yazıları orta düğmenin yazısıyla aynı hizaya gelecek şekilde konumlanır
  const tabPadTop = dip + button / 2 + ring - icon;
  const barHeight = Math.round(tabPadTop + icon + 4 + labelLine + 10);
  const total = rise + barHeight + bottomInset;
  return {
    button,
    ring,
    labelSize,
    labelLine,
    centerSlot,
    icon,
    dip,
    gap,
    rise,
    tabPadTop,
    barHeight,
    total,
  };
}

/** Sabit alt çubuğun ekrandan kapladığı toplam yükseklik (kubbe + çubuk + güvenli alan). */
export function useBottomNavHeight() {
  const { width } = useWindowDimensions();
  const insets = useSafeAreaInsets();
  return metrics(width, insets.bottom).total;
}

const ICONS: Record<string, ComponentType<LucideProps>> = {
  Home: House,
  Reels: Clapperboard,
  Stories: BookOpen,
  Profile: UserRound,
};

export default function BottomNav({
  state,
  descriptors,
  navigation,
}: BottomTabBarProps) {
  const { width } = useWindowDimensions();
  const insets = useSafeAreaInsets();
  const reducedMotion = useReducedMotion();
  const m = metrics(width, insets.bottom);

  // --- Kubbe çizgisi: düz çubuk, yumuşak omuzlar, üstü yuvarlak kubbe ---
  const cx = width / 2;
  const top = 1;
  const base = m.rise;
  const r = m.button / 2 + m.ring + m.gap;
  const shoulder = Math.round(m.button * 0.45);
  const outline =
    `M0 ${base} ` +
    `L${cx - r - shoulder} ${base} ` +
    `C${cx - r - shoulder * 0.35} ${base} ${cx - r - shoulder * 0.15} ${
      base - m.rise * 0.55
    } ${cx - r * 0.82} ${top + m.rise * 0.28} ` +
    `C${cx - r * 0.55} ${top} ${cx + r * 0.55} ${top} ${cx + r * 0.82} ${
      top + m.rise * 0.28
    } ` +
    `C${cx + r + shoulder * 0.15} ${base - m.rise * 0.55} ${
      cx + r + shoulder * 0.35
    } ${base} ${cx + r + shoulder} ${base} ` +
    `L${width} ${base}`;
  const fill = `${outline} L${width} ${m.total} L0 ${m.total} Z`;

  // --- Orta düğmenin basma hareketi: kısa, yalnızca transform ---
  const scale = useRef(new Animated.Value(1)).current;
  const pressTo = (to: number, duration: number) => {
    if (reducedMotion) return;
    Animated.timing(scale, {
      toValue: to,
      duration,
      easing: Easing.out(Easing.cubic),
      useNativeDriver: Platform.OS !== 'web',
    }).start();
  };

  const outer = m.button + m.ring * 2;
  const centerSlot = Math.max(m.centerSlot, outer);
  const buttonTop = m.rise + m.dip - m.button / 2 - m.ring;

  const renderTab = (index: number) => {
    const route = state.routes[index];
    const { options } = descriptors[route.key];
    const label = (options.title ?? route.name) as string;
    const focused = state.index === index;
    const Icon = ICONS[route.name] ?? House;
    const tint = focused ? colors.ink : colors.inkMuted;

    const onPress = () => {
      const event = navigation.emit({
        type: 'tabPress',
        target: route.key,
        canPreventDefault: true,
      });
      if (!focused && !event.defaultPrevented)
        navigation.navigate(route.name, route.params);
    };

    return (
      <Pressable
        key={route.key}
        accessibilityRole="tab"
        accessibilityState={{ selected: focused }}
        aria-selected={focused}
        accessibilityLabel={label}
        onPress={onPress}
        onLongPress={() =>
          navigation.emit({ type: 'tabLongPress', target: route.key })
        }
        style={({ pressed }) => [
          styles.tab,
          { paddingTop: m.tabPadTop },
          pressed && styles.tabPressed,
        ]}
      >
        <Icon size={m.icon} color={tint} strokeWidth={focused ? 2.4 : 1.9} />
        <Text
          style={[
            styles.tabLabel,
            focused && styles.tabLabelActive,
            { color: tint, fontSize: m.labelSize, lineHeight: m.labelLine },
          ]}
          numberOfLines={1}
          allowFontScaling={false} // yazı boyutu ekran genişliğine göre seçilir; büyürse adlar üst üste biner
        >
          {label}
        </Text>
        <View style={[styles.dot, focused && styles.dotActive]} />
      </Pressable>
    );
  };

  const half = Math.ceil(state.routes.length / 2);

  return (
    <View
      style={[styles.wrap, { height: m.total }]}
      pointerEvents="box-none"
      accessibilityRole="tablist"
    >
      <Svg
        width={width}
        height={m.total}
        style={StyleSheet.absoluteFill}
        pointerEvents="none"
      >
        {/* yumuşak üst gölge: çubuğu kayan içerikten ayırır */}
        <Path
          d={outline}
          fill="none"
          stroke={colors.shadow}
          strokeOpacity={0.035}
          strokeWidth={10}
        />
        <Path
          d={outline}
          fill="none"
          stroke={colors.shadow}
          strokeOpacity={0.05}
          strokeWidth={4}
        />
        <Path d={fill} fill={colors.surface} />
        <Path
          d={outline}
          fill="none"
          stroke={colors.hairline}
          strokeWidth={1}
        />
      </Svg>

      <View
        style={[styles.row, { top: m.rise, height: m.barHeight }]}
        pointerEvents="box-none"
      >
        <View style={styles.side}>
          {state.routes.slice(0, half).map((_, i) => renderTab(i))}
        </View>
        <View style={{ width: centerSlot }} />
        <View style={styles.side}>
          {state.routes.slice(half).map((_, i) => renderTab(half + i))}
        </View>
      </View>

      <Pressable
        accessibilityRole="button"
        accessibilityLabel="Hikaye oluştur"
        accessibilityHint="Yeni bir masal oluşturmaya başlar"
        hitSlop={8}
        onPress={() => navigation.navigate('CreateStory')}
        onPressIn={() => pressTo(0.92, motion.pressIn)}
        onPressOut={() => pressTo(1, motion.pressOut)}
        style={[
          styles.center,
          { top: buttonTop, left: cx - centerSlot / 2, width: centerSlot },
        ]}
      >
        {({ pressed }) => (
          <>
            <Animated.View
              style={[
                styles.ring,
                {
                  width: outer,
                  height: outer,
                  borderRadius: outer / 2,
                  transform: [{ scale }],
                },
              ]}
            >
              <View
                style={[
                  styles.button,
                  {
                    width: m.button,
                    height: m.button,
                    borderRadius: m.button / 2,
                    backgroundColor: pressed
                      ? colors.accentPressed
                      : colors.accent,
                  },
                ]}
              >
                <Plus
                  size={Math.round(m.button * 0.46)}
                  color={colors.onAccent}
                  strokeWidth={2.6}
                />
              </View>
            </Animated.View>
            <Text
              style={[
                styles.centerLabel,
                { fontSize: m.labelSize, lineHeight: m.labelLine },
              ]}
              numberOfLines={1}
              allowFontScaling={false}
              importantForAccessibility="no"
              accessibilityElementsHidden
            >
              Hikaye oluştur
            </Text>
          </>
        )}
      </Pressable>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    position: 'absolute',
    left: 0,
    right: 0,
    bottom: 0,
  },
  row: {
    position: 'absolute',
    left: 0,
    right: 0,
    flexDirection: 'row',
  },
  side: {
    flex: 1,
    flexDirection: 'row',
    justifyContent: 'space-evenly',
  },
  // genişlik yazının kendisinden gelir: dar ekranda adlar kesilmez, dokunma alanı en az 48
  tab: {
    alignItems: 'center',
    minWidth: 48,
    minHeight: 48,
    paddingHorizontal: 2,
  },
  tabPressed: {
    opacity: 0.6,
  },
  tabLabel: {
    marginTop: 4,
    fontWeight: '500',
  },
  tabLabelActive: {
    fontWeight: '700',
  },
  dot: {
    width: 4,
    height: 4,
    borderRadius: 2,
    marginTop: 3,
    backgroundColor: 'transparent',
  },
  dotActive: {
    backgroundColor: colors.accent,
  },
  center: {
    position: 'absolute',
    alignItems: 'center',
  },
  ring: {
    backgroundColor: colors.surface,
    alignItems: 'center',
    justifyContent: 'center',
  },
  button: {
    alignItems: 'center',
    justifyContent: 'center',
    shadowColor: colors.shadow,
    shadowOpacity: 0.18,
    shadowRadius: 10,
    shadowOffset: { width: 0, height: 4 },
    elevation: 6,
  },
  centerLabel: {
    marginTop: 4,
    color: colors.ink,
    fontWeight: '700',
  },
});
