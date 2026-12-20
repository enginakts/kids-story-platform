import { useState, type Ref } from 'react';
import {
  Platform,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
  type TextInputInstance,
  type TextInputProps,
} from 'react-native';
import { Eye, EyeOff } from 'lucide-react-native';
import { colors, radius, spacing, touch, type } from '../theme';

export type TextFieldRef = TextInputInstance;

type Props = Omit<TextInputProps, 'ref'> & {
  ref?: Ref<TextFieldRef>;
  label: string;
  error?: string;
  hint?: string;
  password?: boolean;
};

/** Etiketli metin alanı: etiket her zaman görünür, hata alanın hemen altında. */
export default function TextField({
  ref,
  label,
  error,
  hint,
  password = false,
  style,
  onFocus,
  onBlur,
  ...rest
}: Props) {
  const [focused, setFocused] = useState(false);
  const [hidden, setHidden] = useState(true);

  return (
    <View style={styles.wrap}>
      <Text style={styles.label}>{label}</Text>
      <View
        style={[
          styles.field,
          focused && styles.fieldFocused,
          !!error && styles.fieldError,
        ]}
      >
        <TextInput
          ref={ref}
          accessibilityLabel={label}
          accessibilityHint={error ?? hint}
          placeholderTextColor={colors.inkMuted}
          secureTextEntry={password && hidden}
          autoCapitalize={password ? 'none' : rest.autoCapitalize}
          style={[styles.input, style]}
          onFocus={e => {
            setFocused(true);
            onFocus?.(e);
          }}
          onBlur={e => {
            setFocused(false);
            onBlur?.(e);
          }}
          {...rest}
        />
        {password && (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={hidden ? 'Parolayı göster' : 'Parolayı gizle'}
            onPress={() => setHidden(h => !h)}
            hitSlop={8}
            style={styles.eye}
          >
            {hidden ? (
              <Eye size={20} color={colors.inkMuted} />
            ) : (
              <EyeOff size={20} color={colors.inkMuted} />
            )}
          </Pressable>
        )}
      </View>
      {error ? (
        <Text style={styles.error} accessibilityLiveRegion="polite">
          {error}
        </Text>
      ) : hint ? (
        <Text style={styles.hint}>{hint}</Text>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  // minWidth 0: yan yana iki alan (Ad/Soyad) sütununa sığsın, taşmasın
  wrap: { gap: spacing.xs, minWidth: 0 },
  label: { ...type.label, color: colors.ink },
  field: {
    minWidth: 0,
    flexDirection: 'row',
    alignItems: 'center',
    minHeight: 52,
    borderRadius: radius.md,
    borderWidth: 1.5,
    borderColor: colors.border,
    backgroundColor: colors.surface,
  },
  fieldFocused: { borderColor: colors.ink },
  fieldError: { borderColor: colors.danger },
  input: {
    flex: 1,
    minWidth: 0,
    width: '100%',
    ...type.body,
    color: colors.ink,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    minHeight: 50,
    // Web önizlemesinde tarayıcının siyah odak çerçevesi çıkmasın; odak, alanın koyu kenarlığıyla gösteriliyor
    ...Platform.select({ web: { outlineWidth: 0 }, default: {} }),
  },
  eye: {
    width: touch.min,
    height: touch.min,
    alignItems: 'center',
    justifyContent: 'center',
  },
  error: { ...type.caption, color: colors.danger },
  hint: { ...type.caption, color: colors.inkMuted },
});
