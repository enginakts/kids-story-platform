import { Pressable, StyleSheet, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { Sparkles, X } from 'lucide-react-native';
import EmptyState from '../../components/EmptyState';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import type { RootStackParamList } from '../../navigation/types';
import { colors, touch } from '../../theme';

type Props = NativeStackScreenProps<RootStackParamList, 'CreateStory'>;

// Adım adım sihirbaz 5. aşamada yazılacak.
export default function CreateStoryScreen({ navigation }: Props) {
  return (
    <Screen>
      <View style={styles.top}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Kapat"
          onPress={() => navigation.goBack()}
          hitSlop={8}
          style={styles.close}
        >
          <X size={24} color={colors.ink} />
        </Pressable>
      </View>
      <ScreenHeader title="Hikaye oluştur" subtitle="Birkaç adımda çocuğunuza özel bir masal." />
      <EmptyState
        icon={<Sparkles size={28} color={colors.ink} />}
        title="Sihirbaz hazırlanıyor"
        text="Çocuk, kahraman, mekân, tema ve uzunluk seçimleri bir sonraki aşamada eklenecek."
      />
    </Screen>
  );
}

const styles = StyleSheet.create({
  top: { alignItems: 'flex-end', marginBottom: 8, marginRight: -12 },
  close: { width: touch.min, height: touch.min, alignItems: 'center', justifyContent: 'center' },
});
