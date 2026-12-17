import { Pressable, StyleSheet, Text, View } from 'react-native';
import { colors, radius, spacing, touch, type } from '../theme';

type Props<T extends string | number> = {
  label: string;
  options: readonly { value: T; label: string }[];
  value: T | null;
  onChange: (value: T) => void;
  error?: string;
  hint?: string;
};

/** Kısa bir listeden tek seçim (yaş, saat…). Seçili olan hem dolgu hem kalın yazıyla belirtilir. */
export default function ChoiceChips<T extends string | number>({
  label,
  options,
  value,
  onChange,
  error,
  hint,
}: Props<T>) {
  return (
    <View style={styles.wrap}>
      <Text style={styles.label}>{label}</Text>
      <View
        style={styles.row}
        accessibilityRole="radiogroup"
        accessibilityLabel={label}
      >
        {options.map(o => {
          const selected = o.value === value;
          return (
            <Pressable
              key={o.value}
              accessibilityRole="radio"
              accessibilityLabel={`${label}: ${o.label}`}
              accessibilityState={{ checked: selected }}
              aria-checked={selected}
              onPress={() => onChange(o.value)}
              style={({ pressed }) => [
                styles.chip,
                !!error && styles.chipError,
                pressed && styles.chipPressed,
                selected && styles.chipSelected,
              ]}
            >
              <Text style={[styles.text, selected && styles.textSelected]}>
                {o.label}
              </Text>
            </Pressable>
          );
        })}
      </View>
      {error ? (
        <Text style={styles.error} accessibilityLiveRegion="polite">
          {error}
        </Text>
      ) : hint ? (
        <Text style={styles.hint}>{hint}</Text>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: { gap: spacing.xs },
  label: { ...type.label, color: colors.ink },
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  chip: {
    minWidth: touch.min,
    minHeight: touch.min,
    paddingHorizontal: spacing.sm,
    borderRadius: radius.pill,
    borderWidth: 1.5,
    borderColor: colors.border,
    backgroundColor: colors.surface,
    alignItems: 'center',
    justifyContent: 'center',
  },
  chipPressed: { backgroundColor: colors.surfaceMuted },
  chipSelected: { backgroundColor: colors.ink, borderColor: colors.ink },
  chipError: { borderColor: colors.danger },
  text: { ...type.body, color: colors.ink },
  textSelected: { color: colors.background, fontWeight: '700' },
  error: { ...type.caption, color: colors.danger },
  hint: { ...type.caption, color: colors.inkMuted },
});
