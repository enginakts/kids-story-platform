import { useRef, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { Trash2 } from 'lucide-react-native';
import {
  CHILD_AGES,
  CHILD_INTEREST_MAX,
  CHILD_NAME_MAX,
  removeChild,
  saveChild,
} from '../../api/children';
import { ApiError, errorMessage, needsPlan } from '../../api/client';
import Button from '../../components/Button';
import ChoiceChips from '../../components/ChoiceChips';
import ConfirmDialog from '../../components/ConfirmDialog';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import TextField, { type TextFieldRef } from '../../components/TextField';
import type { RootStackParamList } from '../../navigation/types';
import { colors, spacing } from '../../theme';

type Props = NativeStackScreenProps<RootStackParamList, 'ChildForm'>;

const AGE_OPTIONS = CHILD_AGES.map(age => ({
  value: age as number,
  label: String(age),
}));
const BEDTIMES = [
  '19:00',
  '19:30',
  '20:00',
  '20:30',
  '21:00',
  '21:30',
  '22:00',
];
const FIELD_ERRORS = 'Lütfen yukarıda işaretli alanları düzeltin.';
const DEFAULT_BEDTIME = '20:30'; // backend'deki varsayılanla aynı

/** Çocuk ekleme ve düzenleme. Kaldırma yalnızca düzenlemede, onayla. */
export default function ChildFormScreen({ navigation, route }: Props) {
  const child = route.params?.child;
  const [name, setName] = useState(child?.name ?? '');
  const [age, setAge] = useState<number | null>(child?.age ?? null);
  const [animals, setAnimals] = useState(child?.favoriteAnimals ?? '');
  const [favoriteColors, setFavoriteColors] = useState(
    child?.favoriteColors ?? '',
  );
  const [interests, setInterests] = useState(child?.specialInterests ?? '');
  const initialBedtime = child?.bedtimeHour?.slice(0, 5) ?? DEFAULT_BEDTIME;
  const [bedtime, setBedtime] = useState(initialBedtime);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const [removing, setRemoving] = useState(false);
  const [removeError, setRemoveError] = useState<string | null>(null);
  const colorsRef = useRef<TextFieldRef>(null);
  const interestsRef = useRef<TextFieldRef>(null);

  // Web'de listede olmayan bir saat (ör. 20:15) seçilmişse o da seçenek olarak görünür.
  const bedtimeOptions = [...new Set([...BEDTIMES, initialBedtime])]
    .sort()
    .map(t => ({ value: t, label: t }));

  const submit = async () => {
    const next: Record<string, string> = {};
    if (!name.trim()) next.name = 'Takma ad zorunludur';
    if (age === null) next.age = 'Yaş zorunludur';
    setErrors(next);
    setFormError(Object.keys(next).length ? FIELD_ERRORS : null);
    if (age === null || next.name) return;

    setSaving(true);
    try {
      await saveChild(
        {
          name: name.trim(),
          age,
          gender: child?.gender ?? null, // formda sorulmaz; varsa korunur
          favoriteAnimals: animals.trim() || null,
          favoriteColors: favoriteColors.trim() || null,
          specialInterests: interests.trim() || null,
          bedtimeHour: bedtime,
        },
        child?.id,
      );
      navigation.goBack();
    } catch (e) {
      if (needsPlan(e)) {
        navigation.replace('Credits', { notice: e.message });
        return;
      }
      const fields = e instanceof ApiError ? e.fieldErrors : {};
      setErrors(fields);
      setFormError(Object.keys(fields).length ? FIELD_ERRORS : errorMessage(e));
      setSaving(false);
    }
  };

  const remove = async () => {
    if (!child) return;
    setRemoving(true);
    setRemoveError(null);
    try {
      await removeChild(child.id);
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
        title={child ? 'Profili düzenle' : 'Yeni çocuk ekle'}
        subtitle={child ? undefined : 'Soyad veya fotoğraf istemiyoruz.'}
        onBack={() => navigation.goBack()}
      />
      <View style={styles.form}>
        <TextField
          label="Takma ad"
          value={name}
          onChangeText={setName}
          error={errors.name}
          hint="Gerçek ad yerine takma ad da olur."
          maxLength={CHILD_NAME_MAX}
          autoCapitalize="words"
          autoComplete="off"
        />
        <ChoiceChips
          label="Yaş"
          options={AGE_OPTIONS}
          value={age}
          onChange={setAge}
          error={errors.age}
        />
        <TextField
          label="Sevdiği hayvanlar (isteğe bağlı)"
          value={animals}
          onChangeText={setAnimals}
          error={errors.favoriteAnimals}
          placeholder="Kedi, tavşan"
          maxLength={CHILD_INTEREST_MAX}
          returnKeyType="next"
          onSubmitEditing={() => colorsRef.current?.focus()}
        />
        <TextField
          ref={colorsRef}
          label="Sevdiği renkler (isteğe bağlı)"
          value={favoriteColors}
          onChangeText={setFavoriteColors}
          error={errors.favoriteColors}
          placeholder="Mavi, sarı"
          maxLength={CHILD_INTEREST_MAX}
          returnKeyType="next"
          onSubmitEditing={() => interestsRef.current?.focus()}
        />
        <TextField
          ref={interestsRef}
          label="İlgi alanları (isteğe bağlı)"
          value={interests}
          onChangeText={setInterests}
          error={errors.specialInterests}
          hint="Masal yazılırken yapay zekâya ilham olarak gönderilir; kişisel bilgi yazmayın."
          placeholder="Uzay, resim yapmak"
          maxLength={CHILD_INTEREST_MAX}
          returnKeyType="done"
        />
        <ChoiceChips
          label="Uyku saati"
          options={bedtimeOptions}
          value={bedtime}
          onChange={setBedtime}
          error={errors.bedtimeHour}
        />
        <View style={styles.actions}>
          {/* Düğmenin yanında: küçük ekranda hatalı alan yukarıda, görünmeyen yerde kalabilir */}
          <FormError message={formError} />
          <Button
            title={child ? 'Kaydet' : 'Ekle'}
            onPress={submit}
            loading={saving}
          />
          {child ? (
            <Button
              variant="danger"
              title="Profili kaldır"
              icon={<Trash2 size={18} color={colors.danger} />}
              disabled={saving}
              onPress={() => {
                setRemoveError(null);
                setConfirming(true);
              }}
            />
          ) : null}
        </View>
      </View>
      {child ? (
        <ConfirmDialog
          visible={confirming}
          title={`${child.name} profili kaldırılsın mı?`}
          text="Profil; yaş, ilgi alanları ve uyku saatiyle birlikte kalıcı olarak silinir. Kaydettiğiniz masallar kütüphanenizde kalır."
          confirmLabel="Profili kaldır"
          loading={removing}
          error={removeError}
          onConfirm={remove}
          onCancel={() => setConfirming(false)}
        />
      ) : null}
    </Screen>
  );
}

const styles = StyleSheet.create({
  form: { gap: spacing.lg },
  actions: { gap: spacing.sm, marginTop: spacing.xs },
});
