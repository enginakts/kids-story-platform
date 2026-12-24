import { useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import { resendVerification, type Account } from '../../api/account';
import { errorMessage } from '../../api/client';
import Button from '../../components/Button';
import { colors, radius, spacing, type } from '../../theme';

/** Masal oluşturmayı engelleyen durum: e-posta doğrulanmamış ya da kredi bitmiş. Engel yoksa false. */
export const isBlocked = (account: Account) =>
  !account.emailVerified || account.storyCredits < 1;

type Props = {
  account: Account;
  onRecheck: () => Promise<void>;
  /** Kredi bitince paketler ekranını açar; düğme yalnızca gösterilecek paket varsa görünür. */
  onBuy?: () => void;
};

/** Kalan krediyi, engel varsa nedenini ve çözümünü gösterir. */
export default function AccountGate({ account, onRecheck, onBuy }: Props) {
  const [busy, setBusy] = useState<'resend' | 'recheck' | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const run = async (
    kind: 'resend' | 'recheck',
    action: () => Promise<void>,
    done: string | null,
  ) => {
    setBusy(kind);
    setMessage(null);
    try {
      await action();
      setMessage(done);
    } catch (e) {
      setMessage(errorMessage(e));
    } finally {
      setBusy(null);
    }
  };

  if (!isBlocked(account)) {
    return (
      <Text style={styles.credits}>
        Kalan masal krediniz: {account.storyCredits}
      </Text>
    );
  }

  return (
    <View style={styles.notice} accessibilityRole="alert">
      {account.emailVerified ? (
        <>
          <Text style={styles.title}>Masal krediniz kalmadı</Text>
          <Text style={styles.text}>
            Her masal 1 kredi kullanır. Krediniz olmadan yeni masal
            oluşturulamaz.
          </Text>
          {onBuy && account.packagesVisible ? (
            <Button
              title={account.purchasesAvailable ? 'Kredi al' : 'Paketleri gör'}
              onPress={onBuy}
            />
          ) : null}
        </>
      ) : (
        <>
          <Text style={styles.title}>Önce e-posta adresinizi doğrulayın</Text>
          <Text style={styles.text}>
            {account.email} adresine gönderdiğimiz bağlantıya dokunun, sonra
            buraya dönün.
          </Text>
          <Button
            variant="secondary"
            title="Doğruladım, kontrol et"
            loading={busy === 'recheck'}
            disabled={busy !== null}
            onPress={() =>
              run(
                'recheck',
                onRecheck,
                'E-posta adresiniz henüz doğrulanmamış görünüyor.',
              )
            }
          />
          <Button
            variant="text"
            title="Bağlantıyı yeniden gönder"
            loading={busy === 'resend'}
            disabled={busy !== null}
            onPress={() =>
              run('resend', resendVerification, 'Bağlantı yeniden gönderildi.')
            }
          />
        </>
      )}
      {message ? (
        <Text style={styles.text} accessibilityLiveRegion="polite">
          {message}
        </Text>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  credits: { ...type.label, color: colors.inkMuted },
  notice: {
    gap: spacing.xs,
    padding: spacing.md,
    borderRadius: radius.md,
    backgroundColor: colors.surface,
    borderWidth: 1.5,
    borderColor: colors.accentSoft,
  },
  title: { ...type.bodyStrong, color: colors.ink },
  text: {
    ...type.caption,
    fontSize: 14,
    lineHeight: 20,
    color: colors.inkMuted,
  },
});
