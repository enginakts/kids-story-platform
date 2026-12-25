import { useEffect, useRef, useState } from 'react';
import { Linking, Platform, StyleSheet, Text, View } from 'react-native';
import Svg, { Path } from 'react-native-svg';
import { errorMessage } from '../api/client';
import { googleCode, googleEnabled, openGoogle } from '../api/google';
import { useAuth } from '../auth/AuthContext';
import { colors, spacing, type } from '../theme';
import Button from './Button';

type Props = {
  title: string;
  onError: (message: string | null) => void;
};

/**
 * Google ile giriş. Google uygulama içi pencereye izin vermediği için giriş telefonun tarayıcısında yapılır ve
 * bağlantıyla geri dönülür. Sunucuda açık değilse düğme hiç görünmez.
 */
export default function GoogleButton({ title, onError }: Props) {
  const { finishGoogleSignIn } = useAuth();
  const [enabled, setEnabled] = useState(false);
  const [loading, setLoading] = useState(false);
  const secret = useRef<string | null>(null);
  const report = useRef(onError);
  report.current = onError;

  useEffect(() => {
    if (Platform.OS !== 'android') return;
    let active = true;
    googleEnabled()
      .then(on => active && setEnabled(on))
      .catch(() => {});
    const back = Linking.addEventListener('url', async ({ url }) => {
      const code = googleCode(url);
      const mine = secret.current;
      if (!code || !mine) return;
      secret.current = null; // bağlantı ikinci kez gelirse yok sayılır
      setLoading(true);
      try {
        await finishGoogleSignIn(code, mine);
      } catch (e) {
        if (!active) return;
        setLoading(false);
        report.current(errorMessage(e));
      }
    });
    return () => {
      active = false;
      back.remove();
    };
  }, [finishGoogleSignIn]);

  if (!enabled) return null;

  const start = async () => {
    onError(null);
    setLoading(true);
    try {
      secret.current = await openGoogle();
    } catch (e) {
      onError(errorMessage(e));
    } finally {
      setLoading(false); // tarayıcıdan vazgeçip dönen yeniden deneyebilsin
    }
  };

  return (
    <View style={styles.wrap}>
      <View style={styles.or}>
        <View style={styles.line} />
        <Text style={styles.orText}>ya da</Text>
        <View style={styles.line} />
      </View>
      <Button
        variant="secondary"
        title={title}
        icon={<GoogleMark />}
        loading={loading}
        accessibilityHint="Tarayıcıda Google giriş sayfasını açar"
        onPress={start}
      />
    </View>
  );
}

function GoogleMark() {
  return (
    <Svg width={20} height={20} viewBox="0 0 24 24">
      <Path
        fill="#4285F4"
        d="M23.5 12.27c0-.85-.08-1.67-.22-2.45H12v4.64h6.45a5.52 5.52 0 0 1-2.39 3.62v3h3.87c2.26-2.09 3.57-5.16 3.57-8.81z"
      />
      <Path
        fill="#34A853"
        d="M12 24c3.24 0 5.95-1.08 7.93-2.91l-3.87-3c-1.07.72-2.44 1.14-4.06 1.14-3.13 0-5.77-2.11-6.72-4.95H1.29v3.1A12 12 0 0 0 12 24z"
      />
      <Path
        fill="#FBBC05"
        d="M5.28 14.28a7.2 7.2 0 0 1 0-4.56v-3.1H1.29a12 12 0 0 0 0 10.76l3.99-3.1z"
      />
      <Path
        fill="#EA4335"
        d="M12 4.77c1.76 0 3.35.61 4.6 1.8l3.43-3.43A11.5 11.5 0 0 0 12 0 12 12 0 0 0 1.29 6.62l3.99 3.1C6.23 6.88 8.87 4.77 12 4.77z"
      />
    </Svg>
  );
}

const styles = StyleSheet.create({
  wrap: { gap: spacing.md },
  or: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  line: { flex: 1, height: 1, backgroundColor: colors.hairline },
  orText: { ...type.caption, color: colors.inkMuted },
});
