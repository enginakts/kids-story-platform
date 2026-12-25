import { useRef, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import Button from '../../components/Button';
import FormError from '../../components/FormError';
import GoogleButton from '../../components/GoogleButton';
import TextField, { type TextFieldRef } from '../../components/TextField';
import { ApiError } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import type { AuthStackParamList } from '../../navigation/types';
import { colors, type } from '../../theme';
import AuthLayout from './AuthLayout';

type Props = NativeStackScreenProps<AuthStackParamList, 'Login'>;

export default function LoginScreen({ navigation }: Props) {
  const { login } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const passwordRef = useRef<TextFieldRef>(null);

  const submit = async () => {
    const next: Record<string, string> = {};
    if (!email.trim()) next.email = 'E-posta zorunludur';
    if (!password) next.password = 'Parola zorunludur';
    setErrors(next);
    setFormError(null);
    if (Object.keys(next).length) return;

    setLoading(true);
    try {
      await login(email, password);
    } catch (e) {
      if (e instanceof ApiError) {
        setErrors(e.fieldErrors);
        setFormError(e.message);
      } else {
        setFormError('Bir şeyler ters gitti. Lütfen tekrar deneyin.');
      }
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthLayout
      title="Tekrar hoş geldiniz"
      subtitle="Çocuğunuza özel masallara kaldığınız yerden devam edin."
      footer={
        <View style={styles.footerRow}>
          <Text style={styles.footerText}>Hesabınız yok mu?</Text>
          <Button
            variant="text"
            title="Hesap oluşturun"
            onPress={() => navigation.navigate('Register')}
          />
        </View>
      }
    >
      <FormError message={formError} />
      <TextField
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
        password
        autoComplete="current-password"
        textContentType="password"
        returnKeyType="go"
        onSubmitEditing={submit}
      />
      <View style={styles.forgot}>
        <Button
          variant="text"
          title="Parolamı unuttum"
          onPress={() => navigation.navigate('ForgotPassword')}
        />
      </View>
      <Button title="Giriş yap" onPress={submit} loading={loading} />
      <GoogleButton title="Google ile giriş yap" onError={setFormError} />
    </AuthLayout>
  );
}

const styles = StyleSheet.create({
  forgot: { alignItems: 'flex-end', marginTop: -8, marginRight: -12 },
  footerRow: {
    flexDirection: 'row',
    alignItems: 'center',
    flexWrap: 'wrap',
    justifyContent: 'center',
  },
  footerText: { ...type.body, color: colors.inkMuted },
});
