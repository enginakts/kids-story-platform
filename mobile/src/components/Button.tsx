import type { ReactNode } from 'react';
import {
  ActivityIndicator,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { colors, night, radius, spacing, touch, type } from '../theme';

type Variant = 'primary' | 'secondary' | 'danger' | 'text';

type Props = {
  title: string;
  onPress?: () => void;
  variant?: Variant;
  loading?: boolean;
  disabled?: boolean;
  icon?: ReactNode;
  accessibilityHint?: string;
  /** Koyu zemin (okuyucunun gece modu): ikincil ve metin düğmeleri açık renkli çizilir. */
  inverse?: boolean;
};

export default function Button({
  title,
  onPress,
  variant = 'primary',
  loading = false,
  disabled = false,
  icon,
  accessibilityHint,
  inverse = false,
}: Props) {
  const inactive = disabled || loading;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={title}
      accessibilityHint={accessibilityHint}
      accessibilityState={{ disabled: inactive, busy: loading }}
      disabled={inactive}
      onPress={onPress}
      style={({ pressed }) => [
        styles.base,
        variant === 'primary' && styles.primary,
        variant === 'primary' && pressed && styles.primaryPressed,
        variant === 'secondary' && styles.secondary,
        variant === 'secondary' && pressed && styles.secondaryPressed,
        variant === 'danger' && styles.danger,
        variant === 'danger' && pressed && styles.dangerPressed,
        variant === 'text' && styles.text,
        variant === 'text' && pressed && styles.textPressed,
        inverse && variant === 'secondary' && styles.secondaryInverse,
        inactive && styles.inactive,
      ]}
    >
      {loading ? (
        <ActivityIndicator
          color={variant === 'primary' ? colors.onAccent : colors.ink}
        />
      ) : (
        <View style={styles.row}>
          {icon}
          <Text
            style={[
              styles.label,
              variant === 'primary' && styles.primaryLabel,
              variant === 'danger' && styles.dangerLabel,
              variant === 'text' && styles.textLabel,
              inverse && variant !== 'primary' && styles.inverseLabel,
            ]}
          >
            {title}
          </Text>
        </View>
      )}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  base: {
    minHeight: 52,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.lg,
    alignItems: 'center',
    justifyContent: 'center',
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
  },
  primary: { backgroundColor: colors.accent },
  primaryPressed: { backgroundColor: colors.accentPressed },
  secondary: {
    backgroundColor: colors.surface,
    borderWidth: 1.5,
    borderColor: colors.ink,
  },
  secondaryPressed: { backgroundColor: colors.surfaceMuted },
  danger: {
    backgroundColor: colors.surface,
    borderWidth: 1.5,
    borderColor: colors.danger,
  },
  dangerPressed: { backgroundColor: colors.dangerSoft },
  text: { minHeight: touch.min, paddingHorizontal: spacing.sm },
  textPressed: { opacity: 0.6 },
  inactive: { opacity: 0.5 },
  label: { ...type.bodyStrong, color: colors.ink },
  primaryLabel: { color: colors.onAccent },
  dangerLabel: { color: colors.danger },
  textLabel: { textDecorationLine: 'underline' },
  secondaryInverse: { backgroundColor: night.surface, borderColor: night.ink },
  inverseLabel: { color: night.ink },
});
