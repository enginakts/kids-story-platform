import { useState, type ReactNode } from 'react';
import { Image, StyleSheet, View } from 'react-native';
import { useMediaSource } from '../media/useMediaSource';

type Props = {
  /** API'deki resim adresi; null ise yer tutucu görünür. */
  path: string | null;
  /** Ekran okuyucu metni; verilmezse resim süs sayılır. */
  label?: string;
  /** Resim yokken, yüklenirken ya da yüklenemezse görünen içerik. */
  fallback: ReactNode;
};

/** Oturum başlığıyla indirilen sahne resmi; bulunduğu kutuyu doldurur. */
export default function AuthImage({ path, label, fallback }: Props) {
  return path ? (
    <Loaded key={path} path={path} label={label} fallback={fallback} />
  ) : (
    fallback
  );
}

function Loaded({ path, label, fallback }: Props & { path: string }) {
  const { source, failed } = useMediaSource(path);
  const [broken, setBroken] = useState(false);
  const [loaded, setLoaded] = useState(false);
  if (failed || broken) return fallback;
  return (
    <>
      {loaded ? null : fallback}
      {source ? (
        <View style={StyleSheet.absoluteFill}>
          <Image
            source={source}
            resizeMode="cover"
            accessible={!!label}
            accessibilityLabel={label}
            onLoad={() => setLoaded(true)}
            onError={() => setBroken(true)}
            style={styles.image}
          />
        </View>
      ) : null}
    </>
  );
}

const styles = StyleSheet.create({ image: { width: '100%', height: '100%' } });
