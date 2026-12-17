import { StyleSheet, Text, View } from 'react-native';
import { colors, type } from '../theme';

const AVATAR_COLORS = [colors.accent, colors.accentSoft, colors.surfaceMuted];

/** Çocuğun baş harfi; rengi kimliğine göre sabittir. */
export default function ChildAvatar({
  id,
  name,
}: {
  id: number;
  name: string;
}) {
  return (
    <View
      style={[
        styles.avatar,
        { backgroundColor: AVATAR_COLORS[id % AVATAR_COLORS.length] },
      ]}
      importantForAccessibility="no-hide-descendants"
      accessibilityElementsHidden
    >
      <Text style={styles.initial}>
        {name.charAt(0).toLocaleUpperCase('tr')}
      </Text>
    </View>
  );
}

const styles = StyleSheet.create({
  avatar: {
    width: 52,
    height: 52,
    borderRadius: 26,
    alignItems: 'center',
    justifyContent: 'center',
  },
  initial: { ...type.title, color: colors.ink },
});
