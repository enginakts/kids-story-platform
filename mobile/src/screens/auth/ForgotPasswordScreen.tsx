import { useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { MailCheck } from 'lucide-react-native';
import Button from '../../components/Button';
import FormError from '../../components/FormError';
import TextField from '../../components/TextField';
import { api, ApiError } from '../../api/client';
import type { AuthStackParamList } from '../../navigation/types';
import { colors, radius, spacing, type } from '../../theme';
import AuthLayout from './AuthLayout';

type Props = NativeStackScreenProps<AuthStackParamList, 'ForgotPassword'>;

export default function ForgotPasswordScreen({ navigation }: Props) {
  const [email, setEmail] = useState('');
  const [error, setError] = useState<string | undefined>();
  const [formError, setFormError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [sent, setSent] = useState(false);

  const submit = async () => {
    setFormError(null);
    if (!email.trim()) {
      setError('E-posta zorunludur');
      return;
    }
    setError(undefined);
    setLoading(true);
    try {
      await api('/api/v1/auth/password/forgot', {
        method: 'POST',
        body: { email: email.trim() },
        auth: false,
      });
      setSent(true);
    } catch (e) {
      if (e instanceof ApiError) {
        setError(e.fieldErrors.email);
        setFormError(e.fieldErrors.email ? null : e.message);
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
      title="Parolamı unuttum"
      subtitle="E-posta adresinizi yazın; parola sıfırlama bağlantısı gönderelim."
      footer={
        <Button
          variant="text"
          title="Girişe dön"
          onPress={() => navigation.navigate('Login')}
        />
      }
    >
      {sent ? (
        <View style={styles.sent} accessibilityLiveRegion="polite">
          <MailCheck size={22} color={colors.success} />
          <Text style={styles.sentText}>
            Bu adres kayıtlıysa birkaç dakika içinde sıfırlama bağlantısı içeren
            bir e-posta alacaksınız.
          </Text>
        </View>
      ) : (
        <>
          <FormError message={formError} />
          <TextField
            label="E-posta"
            value={email}
            onChangeText={setEmail}
            error={error}
            keyboardType="email-address"
            autoCapitalize="none"
            autoComplete="email"
            textContentType="emailAddress"
            returnKeyType="send"
            onSubmitEditing={submit}
          />
          <Button title="Bağlantı gönder" onPress={submit} loading={loading} />
        </>
      )}
    </AuthLayout>
  );
}

const styles = StyleSheet.create({
  sent: {
    flexDirection: 'row',
    gap: spacing.sm,
    padding: spacing.md,
    borderRadius: radius.md,
    backgroundColor: colors.successSoft,
  },
  sentText: { flex: 1, ...type.body, color: colors.ink },
});
