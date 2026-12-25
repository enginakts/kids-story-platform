import { StyleSheet, Text, View } from 'react-native';
import { Sparkles } from 'lucide-react-native';
import Button from '../../components/Button';
import { colors, night, radius, spacing, type } from '../../theme';

/** Akışta her bu kadar masaldan sonra bir reklam sayfası gelir. */
export const STORIES_PER_AD = 4;

/**
 * Keşfet akışındaki reklam sayfası (Gelişmiş Paket'te gösterilmez). Şimdilik kendi tanıtımımızı gösterir; reklam ağı
 * seçilince yalnızca kartın içi değişir. Yanlışlıkla dokunulmasın diye yalnızca düğme tıklanır ve her zaman "Reklam" yazar.
 */
export default function AdPage({
  height,
  onPackages,
}: {
  height: number;
  onPackages: () => void;
}) {
  return (
    <View style={[styles.page, { height }]}>
      <View style={styles.card}>
        <Text style={styles.label}>Reklam</Text>
        <Sparkles size={36} color={colors.accentSoft} />
        <Text style={styles.title}>Keşfet'i reklamsız gezin</Text>
        <Text style={styles.text}>
          Gelişmiş Paket'te masalların arasına reklam girmez. 50 masal kredisi
          ve 12 ay geçerlilik de içindedir.
        </Text>
        <Button title="Paketleri gör" onPress={onPackages} />
      </View>
      <Text style={styles.hint}>Sonraki masal için yukarı kaydırın</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  page: {
    width: '100%',
    maxWidth: 640,
    alignSelf: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.lg,
    paddingBottom: spacing.xl, // alt çubuğun kubbesi için pay
    gap: spacing.md,
  },
  card: {
    alignItems: 'center',
    gap: spacing.md,
    padding: spacing.lg,
    borderRadius: radius.lg,
    borderWidth: 1,
    borderColor: night.hairline,
    backgroundColor: night.surface,
  },
  label: { ...type.label, color: night.inkMuted, alignSelf: 'flex-start' },
  title: { ...type.heading, color: night.ink, textAlign: 'center' },
  text: { ...type.body, color: night.inkMuted, textAlign: 'center' },
  hint: { ...type.caption, color: night.inkMuted, textAlign: 'center' },
});
