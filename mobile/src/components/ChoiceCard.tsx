import { useState, type ReactNode } from 'react';
import { Image, Pressable, StyleSheet, Text, View } from 'react-native';
import { Check } from 'lucide-react-native';
import { API_BASE_URL } from '../config';
import { colors, radius, spacing, type } from '../theme';

type Props = {
  title: string;
  subtitle?: string;
  selected: boolean;
  onPress: () => void;
  /** Çoklu seçimde onay kutusu, tek seçimde radyo düğmesi olarak okunur. */
  multiple?: boolean;
  disabled?: boolean;
  /** Satırın başındaki öğe (ör. çocuk avatarı). */
  leading?: ReactNode;
  /** Verilirse kart, üstte resim olan iki sütunlu kutu olur; path null ya da yüklenemezse baş harf görünür. */
  picture?: { path: string | null; cover: boolean };
};

/** Sihirbazın seçim kartı. Seçili kart koyu çerçeve ve onay işaretiyle belirtilir. */
export default function ChoiceCard({
  title,
  subtitle,
  selected,
  onPress,
  multiple = false,
  disabled = false,
  leading,
  picture,
}: Props) {
  const [failed, setFailed] = useState(false);
  return (
    <Pressable
      accessibilityRole={multiple ? 'checkbox' : 'radio'}
      accessibilityLabel={subtitle ? `${title}, ${subtitle}` : title}
      accessibilityState={{ checked: selected, disabled }}
      aria-checked={selected}
      disabled={disabled}
      onPress={onPress}
      style={({ pressed }) => [
        styles.card,
        picture ? styles.tile : styles.row,
        pressed && styles.pressed,
        selected && styles.selected,
        disabled && styles.disabled,
      ]}
    >
      {picture ? (
        <View
          style={[
            styles.picture,
            // hazır çizimlerin zemini beyazdır; kenarda şerit kalmasın
            !picture.cover && styles.pictureArt,
          ]}
        >
          {picture.path && !failed ? (
            <Image
              source={{ uri: API_BASE_URL + picture.path }}
              resizeMode={picture.cover ? 'cover' : 'contain'}
              onError={() => setFailed(true)}
              style={styles.image}
              accessible={false}
            />
          ) : (
            <Text style={styles.initial}>
              {title.charAt(0).toLocaleUpperCase('tr')}
            </Text>
          )}
        </View>
      ) : null}
      {leading}
      <View style={picture ? styles.tileText : styles.rowText}>
        <Text style={styles.title}>{title}</Text>
        {subtitle ? <Text style={styles.subtitle}>{subtitle}</Text> : null}
      </View>
      <View
        style={[
          styles.mark,
          picture ? styles.markOnPicture : null,
          selected && styles.markSelected,
        ]}
      >
        {selected ? (
          <Check size={16} color={colors.background} strokeWidth={3} />
        ) : null}
      </View>
    </Pressable>
  );
}

/** Kartların kabı: satırlar alt alta, resimli kutular iki sütun. */
export function ChoiceList({
  label,
  tiles = false,
  children,
}: {
  label: string;
  tiles?: boolean;
  children: ReactNode;
}) {
  return (
    <View style={tiles ? styles.grid : styles.list} accessibilityLabel={label}>
      {children}
    </View>
  );
}

const styles = StyleSheet.create({
  list: { gap: spacing.sm },
  grid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'space-between',
    rowGap: spacing.sm,
  },
  card: {
    borderRadius: radius.md,
    borderWidth: 2,
    borderColor: colors.hairline,
    backgroundColor: colors.surface,
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
    minHeight: 60,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
  tile: { width: '48.3%', overflow: 'hidden' },
  pressed: { backgroundColor: colors.surfaceMuted },
  selected: { borderColor: colors.ink },
  disabled: { opacity: 0.45 },
  picture: {
    width: '100%',
    aspectRatio: 1.15,
    backgroundColor: colors.surfaceMuted,
    alignItems: 'center',
    justifyContent: 'center',
  },
  pictureArt: { backgroundColor: colors.surface },
  image: { width: '100%', height: '100%' },
  initial: { ...type.display, color: colors.ink },
  rowText: { flex: 1 },
  tileText: { padding: spacing.sm },
  title: { ...type.bodyStrong, color: colors.ink },
  subtitle: {
    ...type.caption,
    fontSize: 14,
    lineHeight: 20,
    color: colors.inkMuted,
  },
  mark: {
    width: 26,
    height: 26,
    borderRadius: 13,
    borderWidth: 1.5,
    borderColor: colors.border,
    backgroundColor: colors.surface,
    alignItems: 'center',
    justifyContent: 'center',
  },
  markOnPicture: { position: 'absolute', top: spacing.xs, right: spacing.xs },
  markSelected: { backgroundColor: colors.ink, borderColor: colors.ink },
});
