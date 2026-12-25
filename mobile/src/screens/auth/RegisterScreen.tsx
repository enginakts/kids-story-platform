import { useRef, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import Button from '../../components/Button';
import Checkbox from '../../components/Checkbox';
import FormError from '../../components/FormError';
import GoogleButton from '../../components/GoogleButton';
import TextField, { type TextFieldRef } from '../../components/TextField';
import { ApiError } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import type { AuthStackParamList } from '../../navigation/types';
import { colors, spacing, type } from '../../theme';
import AuthLayout from './AuthLayout';

type Props = NativeStackScreenProps<AuthStackParamList, 'Register'>;

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export default function RegisterScreen({ navigation }: Props) {
  const { register } = useAuth();
  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [consent, setConsent] = useState(false);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const lastRef = useRef<TextFieldRef>(null);
  const emailRef = useRef<TextFieldRef>(null);
  const passwordRef = useRef<TextFieldRef>(null);

  const submit = async () => {
    // Backend ile aynı kurallar ve mesajlar (ParentRegisterRequest)
    const next: Record<string, string> = {};
    if (!firstName.trim()) next.firstName = 'Ad zorunludur';
    if (!lastName.trim()) next.lastName = 'Soyad zorunludur';
    if (!email.trim()) next.email = 'E-posta zorunludur';
    else if (!EMAIL.test(email.trim()))
      next.email = 'Geçerli bir e-posta girin';
    if (!password) next.password = 'Parola zorunludur';
    else if (password.length < 8 || password.length > 72)
      next.password = 'Parola 8-72 karakter olmalıdır';
    if (!consent) next.consent = 'Devam etmek için ebeveyn onayı gereklidir';
    setErrors(next);
    setFormError(null);
    if (Object.keys(next).length) return;

    setLoading(true);
    try {
      await register({ firstName, lastName, email, password, consent });
    } catch (e) {
      if (e instanceof ApiError) {
        setErrors(e.fieldErrors);
        setFormError(Object.keys(e.fieldErrors).length ? null : e.message);
      } else {
        setFormError('Bir şeyler ters gitti. Lütfen tekrar deneyin.');
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthLayout
      onBack={() =>
        navigation.canGoBack()
          ? navigation.goBack()
          : navigation.navigate('Login')
      }
      title="Ebeveyn hesabı oluşturun"
      subtitle="Hesabı ebeveyn açar; masallar çocuğunuzun profiline göre hazırlanır."
      footer={
        <View style={styles.footerRow}>
          <Text style={styles.footerText}>Hesabınız var mı?</Text>
          <Button
            variant="text"
            title="Giriş yapın"
            onPress={() => navigation.navigate('Login')}
          />
        </View>
      }
    >
      <FormError message={formError} />
      <View style={styles.nameRow}>
        <View style={styles.nameCol}>
          <TextField
            label="Ad"
            value={firstName}
            onChangeText={setFirstName}
            error={errors.firstName}
            autoComplete="given-name"
            textContentType="givenName"
            returnKeyType="next"
            onSubmitEditing={() => lastRef.current?.focus()}
          />
        </View>
        <View style={styles.nameCol}>
          <TextField
            ref={lastRef}
            label="Soyad"
            value={lastName}
            onChangeText={setLastName}
            error={errors.lastName}
            autoComplete="family-name"
            textContentType="familyName"
            returnKeyType="next"
            onSubmitEditing={() => emailRef.current?.focus()}
          />
        </View>
      </View>
      <TextField
        ref={emailRef}
        label="E-posta"
        value={email}
        onChangeText={setEmail}
        error={errors.email}
        keyboardType="email-address"
        autoCapitalize="none"
        autoComplete="email"
        textContentType="emailAddress"
        returnKeyType="next"
        onSubmitEditing={() => passwordRef.current?.focus()}
      />
      <TextField
        ref={passwordRef}
        label="Parola"
        value={password}
        onChangeText={setPassword}
        error={errors.password}
        hint="En az 8 karakter"
        password
        autoComplete="new-password"
        textContentType="newPassword"
        returnKeyType="done"
      />
      <Checkbox checked={consent} onChange={setConsent} error={errors.consent}>
        18 yaşından büyük olduğumu ve çocuğum adına KVKK aydınlatma metnini
        onayladığımı kabul ediyorum.
      </Checkbox>
      <Button title="Hesap oluştur" onPress={submit} loading={loading} />
      <GoogleButton title="Google ile devam et" onError={setFormError} />
    </AuthLayout>
  );
}

const styles = StyleSheet.create({
  nameRow: { flexDirection: 'row', gap: spacing.sm },
  nameCol: { flex: 1, minWidth: 0 },
  footerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    flexWrap: 'wrap',
    justifyContent: 'center',
  },
  footerText: { ...type.body, color: colors.inkMuted },
});
