import { StyleSheet, Text, View } from 'react-native';
import { CircleAlert } from 'lucide-react-native';
import { colors, radius, spacing, type } from '../theme';

/** Forma ait genel hata (alan dışı), formun en üstünde. */
export default function FormError({ message }: { message?: string | null }) {
  if (!message) return null;
  return (
    <View
      style={styles.wrap}
      accessibilityRole="alert"
      accessibilityLiveRegion="assertive"
    >
      <CircleAlert size={18} color={colors.danger} />
      <Text style={styles.text}>{message}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    flexDirection: 'row',
    gap: spacing.xs,
    alignItems: 'flex-start',
    padding: spacing.sm,
    borderRadius: radius.sm,
    backgroundColor: colors.dangerSoft,
  },
  text: {
    flex: 1,
    ...type.caption,
    fontSize: 14,
    lineHeight: 20,
    color: colors.danger,
  },
});
