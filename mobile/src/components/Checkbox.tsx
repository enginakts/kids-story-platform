import type { ReactNode } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { Check } from 'lucide-react-native';
import { colors, night, radius, spacing, touch, type } from '../theme';

type Props = {
  checked: boolean;
  onChange: (checked: boolean) => void;
  children: ReactNode;
  error?: string;
  /** Koyu zemin (okuyucunun gece modu). */
  inverse?: boolean;
};

export default function Checkbox({
  checked,
  onChange,
  children,
  error,
  inverse = false,
}: Props) {
  return (
    <View style={styles.wrap}>
      <Pressable
        accessibilityRole="checkbox"
        accessibilityState={{ checked }}
        aria-checked={checked}
        onPress={() => onChange(!checked)}
        style={styles.row}
      >
        <View
          style={[
            styles.box,
            inverse && styles.boxInverse,
            checked && styles.boxChecked,
            !!error && styles.boxError,
          ]}
        >
          {checked && (
            <Check size={16} color={colors.onAccent} strokeWidth={3} />
          )}
        </View>
        <Text style={[styles.text, inverse && styles.textInverse]}>
          {children}
        </Text>
      </Pressable>
      {error ? <Text style={styles.error}>{error}</Text> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { gap: spacing.xxs },
  row: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: spacing.sm,
    minHeight: touch.min,
    paddingVertical: spacing.xxs,
  },
  box: {
    width: 24,
    height: 24,
    marginTop: 1,
    borderRadius: radius.sm / 2,
    borderWidth: 1.5,
    borderColor: colors.ink,
    backgroundColor: colors.surface,
    alignItems: 'center',
    justifyContent: 'center',
  },
  boxInverse: { borderColor: night.ink, backgroundColor: night.surface },
  textInverse: { color: night.ink },
  boxChecked: { backgroundColor: colors.accent, borderColor: colors.accent },
  boxError: { borderColor: colors.danger },
  text: {
    flex: 1,
    ...type.caption,
    fontSize: 14,
    lineHeight: 20,
    color: colors.ink,
  },
  error: { ...type.caption, color: colors.danger, marginLeft: 24 + spacing.sm },
});
