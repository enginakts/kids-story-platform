// Yalnızca web önizlemesi: react-native-web'i kullanır, eksik kalan küçük React Native API'lerini tamamlar.
import { version } from 'react-native/package.json';

export * from 'react-native-web';

export const ReactNativeVersion = {
  getVersionString: () => version,
};
