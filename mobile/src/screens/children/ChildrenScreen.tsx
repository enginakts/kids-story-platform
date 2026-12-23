import { memo, useCallback, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { useFocusEffect, useNavigation } from '@react-navigation/native';
import type { NativeStackNavigationProp } from '@react-navigation/native-stack';
import { ChevronRight, CloudOff, Plus, UsersRound } from 'lucide-react-native';
import { listChildren, type Child } from '../../api/children';
import { errorMessage } from '../../api/client';
import Button from '../../components/Button';
import ChildAvatar from '../../components/ChildAvatar';
import EmptyState from '../../components/EmptyState';
import FormError from '../../components/FormError';
import Screen from '../../components/Screen';
import ScreenHeader from '../../components/ScreenHeader';
import type { RootStackParamList } from '../../navigation/types';
import { colors, radius, spacing, type } from '../../theme';

const ChildCard = memo(
  ({ child, onPress }: { child: Child; onPress: (child: Child) => void }) => {
    const likes = [
      child.favoriteAnimals,
      child.favoriteColors,
      child.specialInterests,
    ]
      .filter(Boolean)
      .join(' · ');
    const bedtime = child.bedtimeHour?.slice(0, 5);
    const details = `${child.age} yaş${
      bedtime ? ` · Uyku saati ${bedtime}` : ''
    }`;
    return (
      <Pressable
        accessibilityRole="button"
        accessibilityLabel={`${child.name}, ${details}`}
        accessibilityHint="Çocuğun masallarını ve profilini açar"
        onPress={() => onPress(child)}
        style={({ pressed }) => [styles.card, pressed && styles.cardPressed]}
      >
        <ChildAvatar id={child.id} name={child.name} />
        <View style={styles.info}>
          <Text style={styles.name} numberOfLines={1}>
            {child.name}
          </Text>
          <Text style={styles.details}>{details}</Text>
          {likes ? (
            <Text style={styles.details} numberOfLines={1}>
              {likes}
            </Text>
          ) : null}
        </View>
        <ChevronRight size={20} color={colors.inkMuted} />
      </Pressable>
    );
  },
);
ChildCard.displayName = 'ChildCard';

export default function ChildrenScreen() {
  const navigation =
    useNavigation<NativeStackNavigationProp<RootStackParamList>>();
  const [children, setChildren] = useState<Child[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [refreshing, setRefreshing] = useState(false);

  const load = useCallback(async () => {
    try {
      setChildren(await listChildren());
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, []);

  // Ekrana her dönüşte (ekleme ya da düzenlemeden sonra) liste sessizce tazelenir.
  useFocusEffect(
    useCallback(() => {
      load();
    }, [load]),
  );

  const refresh = useCallback(async () => {
    setRefreshing(true);
    await load();
    setRefreshing(false);
  }, [load]);

  const add = () => navigation.navigate('ChildForm');
  const open = useCallback(
    (child: Child) => navigation.navigate('ChildStories', { child }),
    [navigation],
  );

  return (
    <Screen onRefresh={refresh} refreshing={refreshing}>
      <ScreenHeader
        onBack={navigation.goBack}
        title="Çocuklarım"
        subtitle="Masallar her çocuğun yaşına ve ilgi alanlarına göre hazırlanır."
      />
      {children === null ? (
        error ? (
          <EmptyState
            icon={<CloudOff size={28} color={colors.ink} />}
            title="Liste yüklenemedi"
            text={error}
            action={
              <Button
                title="Tekrar dene"
                loading={refreshing}
                onPress={refresh}
              />
            }
          />
        ) : (
          <ActivityIndicator
            size="large"
            color={colors.accent}
            accessibilityLabel="Çocuk profilleri yükleniyor"
            style={styles.loading}
          />
        )
      ) : (
        <View style={styles.list}>
          <FormError message={error} />
          {children.length === 0 ? (
            <EmptyState
              icon={<UsersRound size={28} color={colors.ink} />}
              title="Henüz çocuk eklemediniz"
              text="İlk masal için çocuğunuzu birkaç bilgiyle tanıtın. Soyad veya fotoğraf istemiyoruz."
              action={
                <Button
                  title="İlk çocuğu ekle"
                  icon={<Plus size={20} color={colors.onAccent} />}
                  onPress={add}
                />
              }
            />
          ) : (
            <>
              {children.map(child => (
                <ChildCard key={child.id} child={child} onPress={open} />
              ))}
              <Button
                variant="secondary"
                title="Yeni çocuk ekle"
                icon={<Plus size={20} color={colors.ink} />}
                onPress={add}
              />
            </>
          )}
        </View>
      )}
    </Screen>
  );
}

const styles = StyleSheet.create({
  loading: { marginTop: spacing.xxl },
  list: { gap: spacing.sm },
  card: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
    padding: spacing.md,
    borderRadius: radius.md,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.hairline,
  },
  cardPressed: { backgroundColor: colors.surfaceMuted },
  info: { flex: 1 },
  name: { ...type.heading, color: colors.ink },
  details: {
    ...type.caption,
    fontSize: 14,
    lineHeight: 20,
    color: colors.inkMuted,
  },
});
