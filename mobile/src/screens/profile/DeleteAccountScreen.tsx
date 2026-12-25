import { useRef, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { deleteAccount } from '../../api/account';
import { useAuth } from '../../auth/AuthContext';
import Button from '../../components/Button';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import TextField, { type TextFieldRef } from '../../components/TextField';
import { useSubmit } from '../../hooks/useSubmit';
import type { RootStackParamList } from '../../navigation/types';
import { colors, radius, spacing, type } from '../../theme';

type Props = NativeStackScreenProps<RootStackParamList, 'DeleteAccount'>;

/** Web'deki silme penceresiyle aynı kapsam. */
const DELETED = [
  'Hesabınız, giriş bilgileriniz, telefon ve adresiniz',
  'Bütün çocuk profilleri',
  'Bütün masallar, sahne resimleri ve seslendirmeler (yayımlanmış olanlar hariç)',
  'Kendi oluşturduğunuz karakterler ve paylaşımlar',
  'Kredi ve kullanım geçmişiniz, açık oturumlarınız',
];

/** Kalıcı silme iki güvence ister: "SİL" yazmak ve parola (parolasız hesapta yeni yapılmış Google girişi). */
export default function DeleteAccountScreen({ navigation, route }: Props) {
  const { hasPassword } = route.params;
  const { logout } = useAuth();
  const [word, setWord] = useState('');
  const [password, setPassword] = useState('');
  const { loading, errors, formError, submit } = useSubmit();
  const passwordRef = useRef<TextFieldRef>(null);

  const remove = () =>
    submit(
      {
        confirmWord: word.trim() ? undefined : 'Onaylamak için SİL yazın',
        password: password || !hasPassword ? undefined : 'Parolanızı yazın',
      },
      async () => {
        await deleteAccount(word.trim(), password);
        await logout();
      },
    );

  return (
    <Screen keyboard>
      <ScreenHeader title="Hesabımı sil" onBack={() => navigation.goBack()} />
      <View style={styles.form}>
        <View style={styles.warning}>
          <Text style={styles.strong}>
            Bu işlem geri alınamaz. Şunların hepsi silinir:
          </Text>
          {DELETED.map(item => (
            <Text key={item} style={styles.text}>
              • {item}
            </Text>
          ))}
          <Text style={styles.text}>
            Keşfet'te yayımlanmış masallarınız silinmez; içlerinde geçen
            çocuğunuzun adı “Minik” ile değiştirilir, seslendirmeleri silinir ve
            masal artık hesabınızla bağlantılı olmaz.
          </Text>
        </View>
        <TextField
          label="Onaylamak için SİL yazın"
          value={word}
          onChangeText={setWord}
          error={errors.confirmWord}
          autoCapitalize="characters"
          autoCorrect={false}
          returnKeyType="next"
          onSubmitEditing={() => passwordRef.current?.focus()}
        />
        {hasPassword ? (
          <TextField
            ref={passwordRef}
            label="Parolanız"
            value={password}
            onChangeText={setPassword}
            error={errors.password}
            password
            autoComplete="current-password"
            textContentType="password"
          />
        ) : (
          <Text style={styles.text}>
            Hesabınızın parolası yok: silmek için son 10 dakika içinde Google
            ile giriş yapmış olmalısınız.
          </Text>
        )}
        <FormError
          message={
            hasPassword ? formError : formError ?? errors.password ?? null
          }
        />
        <Button
          variant="danger"
          title="Kalıcı olarak sil"
          loading={loading}
          onPress={remove}
        />
        <Button
          variant="secondary"
          title="Vazgeç"
          disabled={loading}
          onPress={() => navigation.goBack()}
        />
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({
  form: { gap: spacing.md },
  warning: {
    gap: spacing.xs,
    padding: spacing.md,
    borderRadius: radius.md,
    backgroundColor: colors.dangerSoft,
  },
  strong: { ...type.bodyStrong, color: colors.danger },
  text: { ...type.caption, fontSize: 14, lineHeight: 20, color: colors.ink },
});
