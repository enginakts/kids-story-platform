import { Image } from 'react-native';

const LOGO = require('../assets/logo.png');
/** Kırpılmış logonun en/boy oranı (1924 × 1745). */
const RATIO = 1924 / 1745;

/**
 * Uygulama logosu: kitap okuyan mavi gezegen. Uygulama simgesi ve açılış ekranı da aynı çizimden üretildi
 * (android/app/src/main/res/mipmap-*). Süs öğesidir; yanında her zaman "Masal Dünyası" yazar, ekran okuyucudan gizlenir.
 * size: logonun yüksekliği.
 */
export default function BrandMark({ size = 36 }: { size?: number }) {
  return (
    <Image
      source={LOGO}
      style={{ width: Math.round(size * RATIO), height: size }}
      resizeMode="contain"
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
    />
  );
}
