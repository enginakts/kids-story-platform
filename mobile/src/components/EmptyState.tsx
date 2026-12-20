import type { ReactNode } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { colors, radius, spacing, type } from '../theme';

type Props = {
  icon: ReactNode;
  title: string;
  text: string;
  action?: ReactNode;
};

export default function EmptyState({ icon, title, text, action }: Props) {
  return (
    <View style={styles.wrap}>
      <View
        style={styles.icon}
        importantForAccessibility="no-hide-descendants"
        accessibilityElementsHidden
      >
        {icon}
      </View>
      <Text style={styles.title}>{title}</Text>
      <Text style={styles.text}>{text}</Text>
      {action ? <View style={styles.action}>{action}</View> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    alignItems: 'center',
    paddingVertical: spacing.xl,
    paddingHorizontal: spacing.lg,
    borderRadius: radius.lg,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.hairline,
  },
  icon: {
    width: 64,
    height: 64,
    borderRadius: 32,
    backgroundColor: colors.background,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: spacing.md,
  },
  title: { ...type.heading, color: colors.ink, textAlign: 'center' },
  text: {
    ...type.body,
    color: colors.inkMuted,
    textAlign: 'center',
    marginTop: spacing.xxs,
  },
  action: { marginTop: spacing.lg, alignSelf: 'stretch' },
});
