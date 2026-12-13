import { StyleSheet, Text, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';
import type { NativeStackNavigationProp } from '@react-navigation/native-stack';
import { BookHeart, Sparkles, UserRoundPlus, type LucideIcon } from 'lucide-react-native';
import Button from '../../components/Button';
import Screen from '../../components/Screen';
import type { RootStackParamList } from '../../navigation/types';
import { colors, radius, spacing, type } from '../../theme';

const STEPS: { icon: LucideIcon; title: string; text: string }[] = [
  { icon: UserRoundPlus, title: 'Çocuğunuzu tanıtın', text: 'Yaşını, sevdiği hayvanları ve renkleri ekleyin.' },
  { icon: Sparkles, title: 'Kahramanı ve mekânı seçin', text: 'Tema, anlatım biçimi ve uzunluğu belirleyin.' },
  { icon: BookHeart, title: 'Birlikte okuyun ve dinleyin', text: 'Resimli sahneler ve seslendirmeyle masal hazır.' },
];

export default function HomeScreen() {
  const navigation = useNavigation<NativeStackNavigationProp<RootStackParamList>>();

  return (
    <Screen withTabBar>
      <Text style={styles.greeting} accessibilityRole="header">
        İyi geceler
      </Text>
      <Text style={styles.lead}>Bu akşam hangi masalı okuyalım?</Text>

      <View style={styles.hero}>
        <Text style={styles.heroTitle}>Çocuğunuza özel yeni bir masal</Text>
        <Text style={styles.heroText}>
          Birkaç seçim yapın; yapay zekâ resimli ve sesli bir masal hazırlasın.
        </Text>
        <Button title="Hikaye oluştur" onPress={() => navigation.navigate('CreateStory')} />
      </View>

      <Text style={styles.section} accessibilityRole="header">
        Nasıl çalışır
      </Text>
      <View style={styles.steps}>
        {STEPS.map(({ icon: Icon, title, text }, i) => (
          <View key={title} style={styles.step}>
            <View style={styles.stepIcon} importantForAccessibility="no-hide-descendants" accessibilityElementsHidden>
              <Icon size={22} color={colors.ink} />
            </View>
            <View style={styles.stepBody}>
              <Text style={styles.stepTitle}>
                {i + 1}. {title}
              </Text>
              <Text style={styles.stepText}>{text}</Text>
            </View>
          </View>
        ))}
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({
  greeting: { ...type.display, color: colors.ink },
  lead: { ...type.body, color: colors.inkMuted, marginTop: spacing.xxs },
  hero: {
    marginTop: spacing.lg,
    padding: spacing.lg,
    gap: spacing.md,
    borderRadius: radius.lg,
    backgroundColor: colors.ink,
  },
  heroTitle: { ...type.title, color: colors.background },
  heroText: { ...type.body, color: colors.surfaceMuted },
  section: { ...type.heading, color: colors.ink, marginTop: spacing.xl, marginBottom: spacing.sm },
  steps: { gap: spacing.sm },
  step: {
    flexDirection: 'row',
    gap: spacing.md,
    alignItems: 'center',
    padding: spacing.md,
    borderRadius: radius.md,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.hairline,
  },
  stepIcon: {
    width: 44,
    height: 44,
    borderRadius: 22,
    backgroundColor: colors.background,
    alignItems: 'center',
    justifyContent: 'center',
  },
  stepBody: { flex: 1 },
  stepTitle: { ...type.bodyStrong, color: colors.ink },
  stepText: { ...type.caption, fontSize: 14, lineHeight: 20, color: colors.inkMuted },
});
