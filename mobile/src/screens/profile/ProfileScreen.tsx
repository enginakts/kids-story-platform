import { useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { LogOut } from 'lucide-react-native';
import Button from '../../components/Button';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import { useAuth } from '../../auth/AuthContext';
import { colors, spacing } from '../../theme';

// Hesap bilgileri, kullanım ve gizlilik 9. aşamada eklenecek.
export default function ProfileScreen() {
  const { logout } = useAuth();
  const [loading, setLoading] = useState(false);

  return (
    <Screen withTabBar>
      <ScreenHeader title="Profil" subtitle="Hesap bilgileri ve ayarlar." />
      <View style={styles.actions}>
        <Button
          variant="secondary"
          title="Çıkış yap"
          icon={<LogOut size={18} color={colors.ink} />}
          loading={loading}
          onPress={async () => {
            setLoading(true);
            await logout();
          }}
        />
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({
  actions: { marginTop: spacing.md },
});
