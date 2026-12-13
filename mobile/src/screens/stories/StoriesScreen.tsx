import { BookOpen } from 'lucide-react-native';
import EmptyState from '../../components/EmptyState';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import { colors } from '../../theme';

// 6. aşamada backend'deki masal listesine bağlanacak.
export default function StoriesScreen() {
  return (
    <Screen withTabBar>
      <ScreenHeader title="Masallarım" subtitle="Oluşturduğunuz ve kaydettiğiniz masallar." />
      <EmptyState
        icon={<BookOpen size={28} color={colors.ink} />}
        title="Masal listesi hazırlanıyor"
        text="Bu bölüm bir sonraki aşamada masallarınıza bağlanacak."
      />
    </Screen>
  );
}
