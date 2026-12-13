import { UsersRound } from 'lucide-react-native';
import EmptyState from '../../components/EmptyState';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import { colors } from '../../theme';

// 4. aşamada backend'deki çocuk profillerine bağlanacak.
export default function ChildrenScreen() {
  return (
    <Screen withTabBar>
      <ScreenHeader title="Çocuklarım" subtitle="Masallar her çocuğun profiline göre hazırlanır." />
      <EmptyState
        icon={<UsersRound size={28} color={colors.ink} />}
        title="Çocuk profilleri hazırlanıyor"
        text="Bu bölüm bir sonraki aşamada çocuk profillerinize bağlanacak."
      />
    </Screen>
  );
}
