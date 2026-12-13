import type { ReactNode } from 'react';
import { KeyboardAvoidingView, Platform, ScrollView, StyleSheet, View, type ViewStyle } from 'react-native';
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
};

/** Her ekranın kabı: güvenli alan, zemin rengi ve yalnızca içeriğin kaydığı bir ScrollView. */
export default function Screen({ children, withTabBar = false, keyboard = false, contentStyle }: Props) {
  const insets = useSafeAreaInsets();
  const navHeight = useBottomNavHeight();
  const bottom = withTabBar ? navHeight + spacing.lg : insets.bottom + spacing.lg;

  const body = (
    <ScrollView
      style={styles.scroll}
      contentContainerStyle={[
        styles.content,
        { paddingTop: insets.top + spacing.md, paddingBottom: bottom },
        contentStyle,
      ]}
      keyboardShouldPersistTaps="handled"
      showsVerticalScrollIndicator={false}
    >
      {children}
    </ScrollView>
  );

  return (
    <View style={styles.root}>
      {keyboard ? (
        <KeyboardAvoidingView style={styles.root} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
          {body}
        </KeyboardAvoidingView>
      ) : (
        body
      )}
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
  content: {
    flexGrow: 1,
    paddingHorizontal: spacing.lg,
    width: '100%',
    maxWidth: 640, // tablette okunabilir genişlik
    alignSelf: 'center',
  },
});
