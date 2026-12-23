import Svg, { Path } from 'react-native-svg';
import { colors } from '../theme';

/**
 * Marka elması: web'deki symbol#apple ve uygulama simgesiyle aynı çizim
 * (android/app/src/main/res/drawable/ic_launcher_foreground.xml). Süs öğesidir; ekran okuyucudan gizlenir.
 */
export default function BrandMark({ size = 36 }: { size?: number }) {
  return (
    <Svg
      width={size}
      height={size}
      viewBox="0 0 100 100"
      accessibilityElementsHidden
      importantForAccessibility="no-hide-descendants"
    >
      <Path
        fill={colors.accent}
        d="M50 26C40 14 16 12 8 34C1 54 8 78 24 91C32 98 42 99 50 94C58 99 68 98 76 91C92 78 99 54 92 34C84 12 60 14 50 26Z"
      />
      <Path fill={colors.ink} d="M47.5 28c0-9 2.5-17.5 7.5-23.5l4.5 3.2C55 13.6 53 20 53 28z" />
      <Path
        fill={colors.accentSoft}
        d="M58 15.5C63 3.5 78.5 0 89.5 4.5C83.5 15.5 69 21 58 15.5Z"
      />
    </Svg>
  );
}
