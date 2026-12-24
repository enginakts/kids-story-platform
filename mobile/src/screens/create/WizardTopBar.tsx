import { Pressable, StyleSheet, Text, View } from 'react-native';
import { ArrowLeft, X } from 'lucide-react-native';
import { colors, spacing, touch, type } from '../../theme';

/** Sihirbazın üst çubuğu: geri, kapat ve ilerleme. */
type TopBarProps = {
  step?: number;
  total: number;
  onBack?: () => void;
  onClose: () => void;
  disabled?: boolean;
};

export default function WizardTopBar({
  step,
  total,
  onBack,
  onClose,
  disabled = false,
}: TopBarProps) {
  return (
    <View style={styles.top}>
      <View style={styles.topRow}>
        {onBack ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Önceki adım"
            disabled={disabled}
            onPress={onBack}
            style={({ pressed }) => [
              styles.topButton,
              styles.topLeft,
              pressed && styles.faded,
            ]}
          >
            <ArrowLeft size={24} color={colors.ink} />
          </Pressable>
        ) : (
          <View style={styles.topButton} />
        )}
        {step === undefined ? null : (
          <Text style={styles.stepText}>
            Adım {step + 1} / {total}
          </Text>
        )}
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Kapat"
          disabled={disabled}
          onPress={onClose}
          style={({ pressed }) => [
            styles.topButton,
            styles.topRight,
            pressed && styles.faded,
          ]}
        >
          <X size={24} color={colors.ink} />
        </Pressable>
      </View>
      {step === undefined ? null : (
        <View
          style={styles.track}
          importantForAccessibility="no-hide-descendants"
          accessibilityElementsHidden
        >
          <View
            style={[styles.fill, { width: `${((step + 1) / total) * 100}%` }]}
          />
        </View>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  top: { gap: spacing.xs, marginBottom: spacing.lg },
  topRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  topButton: {
    width: touch.min,
    height: touch.min,
    alignItems: 'center',
    justifyContent: 'center',
  },
  topLeft: { marginLeft: -spacing.sm },
  topRight: { marginRight: -spacing.sm },
  faded: { opacity: 0.6 },
  stepText: { ...type.label, color: colors.inkMuted },
  track: {
    height: 6,
    borderRadius: 3,
    backgroundColor: colors.surfaceMuted,
    overflow: 'hidden',
  },
  fill: { height: '100%', borderRadius: 3, backgroundColor: colors.accent },
});
