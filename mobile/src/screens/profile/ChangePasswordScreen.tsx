import { useRef, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { CircleCheck } from 'lucide-react-native';
import { changePassword } from '../../api/account';
import { useAuth } from '../../auth/AuthContext';
import Button from '../../components/Button';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import TextField, { type TextFieldRef } from '../../components/TextField';
import { useSubmit } from '../../hooks/useSubmit';
import type { RootStackParamList } from '../../navigation/types';
import { colors, spacing, type } from '../../theme';

type Props = NativeStackScreenProps<RootStackParamList, 'ChangePassword'>;

export default function ChangePasswordScreen({ navigation, route }: Props) {
  const { hasPassword } = route.params;
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [done, setDone] = useState(false);
  const { logout } = useAuth();
  const { loading, errors, formError, submit } = useSubmit();
  const nextRef = useRef<TextFieldRef>(null);

  const save = () =>
    submit(
      {
        currentPassword:
          current || !hasPassword ? undefined : 'Mevcut parolanızı yazın',
        newPassword:
          next.length < 8 || next.length > 72
            ? 'Yeni parola 8-72 karakter olmalıdır'
            : undefined,
      },
      async () => {
        await changePassword(current, next);
        setDone(true);
      },
    );

  return (
    <Screen keyboard>
      <ScreenHeader
        title={hasPassword ? 'Parola değiştir' : 'Parola belirle'}
        onBack={done ? logout : () => navigation.goBack()}
      />
      {done ? (
        <EmptyState
          icon={<CircleCheck size={28} color={colors.success} />}
          title={hasPassword ? 'Parolanız değişti' : 'Parolanız kaydedildi'}
          text="Güvenliğiniz için bütün cihazlarda oturumunuz kapatıldı. Yeni parolanızla yeniden giriş yapın."
          action={<Button title="Giriş yap" onPress={logout} />}
        />
      ) : (
        <View style={styles.form}>
          {hasPassword ? (
            <TextField
              label="Mevcut parola"
              value={current}
              onChangeText={setCurrent}
              error={errors.currentPassword}
              hint="Hatırlamıyorsanız çıkış yapıp giriş ekranındaki “Parolamı unuttum” bağlantısını kullanın."
              password
              autoComplete="current-password"
              textContentType="password"
              returnKeyType="next"
              onSubmitEditing={() => nextRef.current?.focus()}
            />
          ) : (
            <Text style={styles.note}>
              Hesabınıza Google ile giriyorsunuz. İsterseniz e-posta ve
              parolayla da girebilmek için parola belirleyin.
            </Text>
          )}
          <TextField
            ref={nextRef}
            label="Yeni parola"
            value={next}
            onChangeText={setNext}
            error={errors.newPassword}
            hint="8-72 karakter. Değişince bütün cihazlarda oturum kapanır."
            password
            autoComplete="new-password"
            textContentType="newPassword"
            returnKeyType="done"
            onSubmitEditing={save}
          />
          <FormError
            message={
              hasPassword
                ? formError
                : formError ?? errors.currentPassword ?? null
            }
          />
          <Button
            title={hasPassword ? 'Parolayı değiştir' : 'Parolayı kaydet'}
            loading={loading}
            onPress={save}
          />
        </View>
      )}
    </Screen>
  );
}

const styles = StyleSheet.create({
  form: { gap: spacing.md },
  note: { ...type.body, color: colors.inkMuted },
});
