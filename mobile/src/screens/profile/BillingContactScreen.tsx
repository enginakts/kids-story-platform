import { useCallback, useEffect, useRef, useState } from 'react';
import { ActivityIndicator, StyleSheet, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { CloudOff, Trash2 } from 'lucide-react-native';
import {
  ADDRESS_MAX,
  CITY_MAX,
  deleteBillingContact,
  getBillingContact,
  saveBillingContact,
} from '../../api/account';
import { errorMessage } from '../../api/client';
import Button from '../../components/Button';
import ConfirmDialog from '../../components/ConfirmDialog';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import TextField, { type TextFieldRef } from '../../components/TextField';
import { useSubmit } from '../../hooks/useSubmit';
import type { RootStackParamList } from '../../navigation/types';
import { colors, spacing } from '../../theme';

type Props = NativeStackScreenProps<RootStackParamList, 'BillingContact'>;

/** Ödeme ve fatura için telefon ve adres: ekleme, değiştirme, silme. */
export default function BillingContactScreen({ navigation }: Props) {
  const [loaded, setLoaded] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [exists, setExists] = useState(false);
  const [phone, setPhone] = useState('');
  const [city, setCity] = useState('');
  const [address, setAddress] = useState('');
  const { loading, errors, formError, submit } = useSubmit();
  const [confirming, setConfirming] = useState(false);
  const [removing, setRemoving] = useState(false);
  const [removeError, setRemoveError] = useState<string | null>(null);
  const cityRef = useRef<TextFieldRef>(null);
  const addressRef = useRef<TextFieldRef>(null);

  const load = useCallback(async () => {
    setLoadError(null);
    try {
      const contact = await getBillingContact();
      if (contact) {
        setExists(true);
        setPhone(contact.phone);
        setCity(contact.city);
        setAddress(contact.address);
      }
      setLoaded(true);
    } catch (e) {
      setLoadError(errorMessage(e));
    }
  }, []);
  useEffect(() => {
    load();
  }, [load]);

  const save = () =>
    submit(
      {
        phone: phone.trim() ? undefined : 'Telefon zorunludur',
        city: city.trim() ? undefined : 'İl zorunludur',
        address: address.trim() ? undefined : 'Adres zorunludur',
      },
      async () => {
        await saveBillingContact({
          phone: phone.trim(),
          city: city.trim(),
          address: address.trim(),
        });
        navigation.goBack();
      },
    );

  const remove = async () => {
    setRemoving(true);
    setRemoveError(null);
    try {
      await deleteBillingContact();
      setConfirming(false);
      navigation.goBack();
    } catch (e) {
      setRemoveError(errorMessage(e));
      setRemoving(false);
    }
  };

  return (
    <Screen keyboard>
      <ScreenHeader
        title="Telefon ve adres"
        subtitle="İsteğe bağlıdır; yalnızca kredi satın alırken ödeme ve fatura için kullanılır."
        onBack={() => navigation.goBack()}
      />
      {loaded ? (
        <View style={styles.form}>
          <TextField
            label="Cep telefonu"
            value={phone}
            onChangeText={setPhone}
            error={errors.phone}
            placeholder="05XX XXX XX XX"
            keyboardType="phone-pad"
            autoComplete="tel"
            maxLength={20}
            returnKeyType="next"
            onSubmitEditing={() => cityRef.current?.focus()}
          />
          <TextField
            ref={cityRef}
            label="İl"
            value={city}
            onChangeText={setCity}
            error={errors.city}
            maxLength={CITY_MAX}
            autoCapitalize="words"
            autoComplete="postal-address-region"
            returnKeyType="next"
            onSubmitEditing={() => addressRef.current?.focus()}
          />
          <TextField
            ref={addressRef}
            label="Adres"
            value={address}
            onChangeText={setAddress}
            error={errors.address}
            hint="İlçe, mahalle, sokak ve kapı numarası."
            maxLength={ADDRESS_MAX}
            autoComplete="street-address"
            multiline
            style={styles.address}
          />
          <FormError message={formError} />
          <Button title="Kaydet" loading={loading} onPress={save} />
          {exists ? (
            <Button
              variant="danger"
              title="Telefon ve adresi sil"
              icon={<Trash2 size={18} color={colors.danger} />}
              disabled={loading}
              onPress={() => {
                setRemoveError(null);
                setConfirming(true);
              }}
            />
          ) : null}
        </View>
      ) : loadError ? (
        <EmptyState
          icon={<CloudOff size={28} color={colors.ink} />}
          title="Bilgiler yüklenemedi"
          text={loadError}
          action={<Button title="Tekrar dene" onPress={load} />}
        />
      ) : (
        <ActivityIndicator
          size="large"
          color={colors.accent}
          accessibilityLabel="Yükleniyor"
        />
      )}
      <ConfirmDialog
        visible={confirming}
        title="Telefon ve adres silinsin mi?"
        text="Kayıtlı telefon ve adresiniz hesabınızdan silinir. İstediğinizde yeniden ekleyebilirsiniz."
        confirmLabel="Sil"
        loading={removing}
        error={removeError}
        onConfirm={remove}
        onCancel={() => setConfirming(false)}
      />
    </Screen>
  );
}

const styles = StyleSheet.create({
  form: { gap: spacing.md },
  address: { minHeight: 96, textAlignVertical: 'top' },
});
