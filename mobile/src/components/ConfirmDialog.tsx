import type { ReactNode } from 'react';
import {
  KeyboardAvoidingView,
  Modal,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { colors, radius, spacing, type } from '../theme';
import Button from './Button';
import FormError from './FormError';

type Props = {
  visible: boolean;
  title: string;
  text: string;
  confirmLabel: string;
  loading?: boolean;
  error?: string | null;
  onConfirm: () => void;
  onCancel: () => void;
  variant?: 'danger' | 'primary';
  /** Metnin altındaki ek içerik (ör. ad alanı). */
  children?: ReactNode;
  /** false: yalnızca onay düğmesi gösterilir (ör. "Tamam" bilgisi). */
  cancellable?: boolean;
};

/** Geri alınması zor işlemler için onay. (Alert.alert web önizlemesinde çalışmadığı için kendi penceremiz.) */
export default function ConfirmDialog({
  visible,
  title,
  text,
  confirmLabel,
  loading = false,
  error,
  onConfirm,
  onCancel,
  variant = 'danger',
  children,
  cancellable = true,
}: Props) {
  const cancel = () => {
    if (!loading) onCancel();
  };
  return (
    <Modal
      visible={visible}
      transparent
      animationType="fade"
      onRequestClose={cancel}
    >
      <KeyboardAvoidingView style={styles.backdrop} behavior="padding">
        <ScrollView
          accessibilityViewIsModal
          keyboardShouldPersistTaps="handled"
          style={styles.card}
          contentContainerStyle={styles.content}
        >
          <Text style={styles.title} accessibilityRole="header">
            {title}
          </Text>
          <Text style={styles.text}>{text}</Text>
          {children}
          <FormError message={error} />
          <View style={styles.actions}>
            <Button
              variant={variant}
              title={confirmLabel}
              loading={loading}
              onPress={onConfirm}
            />
            {cancellable ? (
              <Button
                variant="secondary"
                title="Vazgeç"
                disabled={loading}
                onPress={cancel}
              />
            ) : null}
          </View>
        </ScrollView>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  backdrop: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    padding: spacing.lg,
    backgroundColor: colors.backdrop,
  },
  // küçük ekranda, büyük yazıda ya da klavye açıkken sığmazsa içi kayar
  card: {
    flexGrow: 0,
    width: '100%',
    maxWidth: 420,
    borderRadius: radius.lg,
    backgroundColor: colors.surface,
  },
  content: { padding: spacing.lg, gap: spacing.sm },
  title: { ...type.heading, color: colors.ink },
  text: { ...type.body, color: colors.inkMuted },
  actions: { gap: spacing.sm, marginTop: spacing.sm },
});
