module.exports = {
  preset: '@react-native/jest-preset',
  // Yük altındaki bilgisayarda uzun ekran akışları 5 saniyeyi aşabiliyor
  testTimeout: 20000,
  setupFiles: ['./jest.setup.js'],
  // lucide'nin CommonJS derlemesi (Jest .mjs dosyalarını dönüştürmez)
  moduleNameMapper: {
    '^lucide-react-native$':
      '<rootDir>/node_modules/lucide-react-native/dist/cjs/lucide-react-native.js',
  },
  // ES modülü olarak yayımlanan paketler de Babel'den geçmeli
  transformIgnorePatterns: [
    'node_modules/(?!((jest-)?react-native|@react-native(-community)?|@react-navigation|react-native-.*|lucide-react-native)/)',
  ],
};
