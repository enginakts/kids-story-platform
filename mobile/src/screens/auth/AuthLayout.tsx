import type { ReactNode } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import BrandMark from '../../components/BrandMark';
import Screen from '../../components/Screen';
import { colors, radius, spacing, type } from '../../theme';

type Props = { title: string; subtitle?: string; children: ReactNode; footer?: ReactNode };

/** Giriş öncesi ekranların ortak düzeni: marka, başlık, form kartı, alt bağlantı. */
export default function AuthLayout({ title, subtitle, children, footer }: Props) {
  return (
    <Screen keyboard contentStyle={styles.content}>
      <View style={styles.brand}>
        <BrandMark size={36} />
        <Text style={styles.brandName}>Masal Dünyası</Text>
      </View>

      <Text style={styles.title} accessibilityRole="header">
        {title}
      </Text>
      {subtitle ? <Text style={styles.subtitle}>{subtitle}</Text> : null}

      <View style={styles.card}>{children}</View>

      {footer ? <View style={styles.footer}>{footer}</View> : null}
    </Screen>
  );
}

const styles = StyleSheet.create({
  content: { paddingTop: spacing.xl },
  brand: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm, marginBottom: spacing.xl },
  brandName: { ...type.heading, color: colors.ink },
  title: { ...type.display, color: colors.ink },
  subtitle: { ...type.body, color: colors.inkMuted, marginTop: spacing.xs },
  card: {
    marginTop: spacing.lg,
    padding: spacing.lg,
    gap: spacing.md,
    borderRadius: radius.lg,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.hairline,
  },
  footer: { marginTop: spacing.lg, alignItems: 'center' },
});
