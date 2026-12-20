import type { ReactNode } from 'react';
import {
  KeyboardAvoidingView,
  RefreshControl,
  ScrollView,
  StyleSheet,
  View,
  type ViewStyle,
} from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { colors, spacing } from '../theme';
import { useBottomNavHeight } from './BottomNav';

type Props = {
  children: ReactNode;
  /** Sekme ekranlarında içerik sabit alt çubuğun altında kalmasın diye alttan boşluk bırakılır. */
  withTabBar?: boolean;
  /** Formlu ekranlarda klavye açılınca içerik yukarı kayar. */
  keyboard?: boolean;
  contentStyle?: ViewStyle;
  /** Verilirse içerik aşağı çekilerek yenilenir. */
  onRefresh?: () => void;
  refreshing?: boolean;
  /** İçerik kayarken ekranın altında sabit kalan alan (ör. sihirbazın düğmesi). */
  footer?: ReactNode;
};

/** Her ekranın kabı: güvenli alan, zemin rengi ve yalnızca içeriğin kaydığı bir ScrollView. */
export default function Screen({
  children,
  withTabBar = false,
  keyboard = false,
  contentStyle,
  onRefresh,
  refreshing = false,
  footer,
}: Props) {
  const insets = useSafeAreaInsets();
  const navHeight = useBottomNavHeight();
  const bottom = withTabBar
    ? navHeight + spacing.lg
    : (footer ? 0 : insets.bottom) + spacing.lg;

  const body = (
    <ScrollView
      style={styles.scroll}
      contentContainerStyle={[
        styles.content,
        { paddingBottom: bottom },
        contentStyle,
      ]}
      keyboardShouldPersistTaps="handled"
      showsVerticalScrollIndicator={false}
      refreshControl={
        onRefresh ? (
          <RefreshControl
            refreshing={refreshing}
            onRefresh={onRefresh}
            tintColor={colors.accent}
            colors={[colors.accent]}
          />
        ) : undefined
      }
    >
      {children}
    </ScrollView>
  );

  return (
    // üst boşluk kayan içeriğin dışında: yazılar saatin ve bildirim simgelerinin altına girmez
    <View style={[styles.root, { paddingTop: insets.top }]}>
      {keyboard ? (
        <KeyboardAvoidingView style={styles.root} behavior="padding">
          {body}
        </KeyboardAvoidingView>
      ) : (
        body
      )}
      {footer ? (
        <View
          style={[styles.footer, { paddingBottom: insets.bottom + spacing.md }]}
        >
          <View style={styles.footerContent}>{footer}</View>
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  root: {
    flex: 1,
    minHeight: 0,
    backgroundColor: colors.background,
  },
  scroll: {
    flex: 1,
  },
  footer: {
    paddingTop: spacing.sm,
    paddingHorizontal: spacing.lg,
    backgroundColor: colors.background,
    borderTopWidth: 1,
    borderTopColor: colors.hairline,
  },
  // içerikle aynı hizada: 640'lık genişliğe içeriğin yan boşlukları dahildir
  footerContent: {
    width: '100%',
    maxWidth: 640 - 2 * spacing.lg,
    alignSelf: 'center',
  },
  content: {
    flexGrow: 1,
    paddingTop: spacing.md,
    paddingHorizontal: spacing.lg,
    width: '100%',
    maxWidth: 640, // tablette okunabilir genişlik
    alignSelf: 'center',
  },
});
