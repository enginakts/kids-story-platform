import { useRef, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { ACCOUNT_NAME_MAX, updateName } from '../../api/account';
import Button from '../../components/Button';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import TextField, { type TextFieldRef } from '../../components/TextField';
import { useSubmit } from '../../hooks/useSubmit';
import type { RootStackParamList } from '../../navigation/types';
import { spacing } from '../../theme';

type Props = NativeStackScreenProps<RootStackParamList, 'EditName'>;

export default function EditNameScreen({ navigation, route }: Props) {
  const { account } = route.params;
  const [firstName, setFirstName] = useState(account.firstName);
  const [lastName, setLastName] = useState(account.lastName);
  const { loading, errors, formError, submit } = useSubmit();
  const lastRef = useRef<TextFieldRef>(null);

  const save = () =>
    submit(
      {
        firstName: firstName.trim() ? undefined : 'Ad zorunludur',
        lastName: lastName.trim() ? undefined : 'Soyad zorunludur',
      },
      async () => {
        await updateName(firstName.trim(), lastName.trim());
        navigation.goBack();
      },
    );

  return (
    <Screen keyboard>
      <ScreenHeader title="Ad ve soyad" onBack={() => navigation.goBack()} />
      <View style={styles.form}>
        <TextField
          label="Ad"
          value={firstName}
          onChangeText={setFirstName}
          error={errors.firstName}
          maxLength={ACCOUNT_NAME_MAX}
          autoComplete="given-name"
          returnKeyType="next"
          onSubmitEditing={() => lastRef.current?.focus()}
        />
        <TextField
          ref={lastRef}
          label="Soyad"
          value={lastName}
          onChangeText={setLastName}
          error={errors.lastName}
          maxLength={ACCOUNT_NAME_MAX}
          autoComplete="family-name"
          returnKeyType="done"
          onSubmitEditing={save}
        />
        <FormError message={formError} />
        <Button title="Kaydet" loading={loading} onPress={save} />
      </View>
    </Screen>
  );
}

const styles = StyleSheet.create({ form: { gap: spacing.md } });
