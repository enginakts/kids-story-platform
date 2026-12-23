/**
 * Telefon önizlemesi: React Native kodunu react-native-web ile tarayıcıda çalıştırır.
 * Çalıştırma: npm run web  →  http://localhost:8081
 */
const path = require('path');
const HtmlWebpackPlugin = require('html-webpack-plugin');
const webpack = require('webpack');

const root = __dirname;
// Derlenmemiş (Flow/JSX içeren) React Native paketleri de Babel'den geçmeli
const compileModules = ['@react-native', 'react-native-safe-area-context'];

module.exports = {
  mode: 'development',
  entry: path.join(root, 'web/index.js'),
  output: { path: path.join(root, 'web/dist'), filename: 'bundle.js', publicPath: '/' },
  devtool: 'eval-cheap-module-source-map',
  resolve: {
    extensions: ['.web.tsx', '.web.ts', '.web.js', '.tsx', '.ts', '.js', '.json'],
    alias: {
      'react-native$': path.join(root, 'web/react-native.js'),
    },
  },
  module: {
    rules: [
      // ES modülü olarak yayımlanan paketler (React Navigation…) uzantısız ve platforma özel (.web.js) içe aktarır
      { test: /\.m?js$/, resolve: { fullySpecified: false } },
      {
        test: /\.[jt]sx?$/,
        include: [
          path.join(root, 'App.tsx'),
          path.join(root, 'src'),
          path.join(root, 'web'),
          ...compileModules.map(m => path.join(root, 'node_modules', m)),
        ],
        use: {
          loader: 'babel-loader',
          options: {
            cacheDirectory: true,
            babelrc: false,
            configFile: false,
            presets: ['module:@react-native/babel-preset'],
          },
        },
      },
      { test: /\.(png|jpe?g|gif|svg)$/i, type: 'asset/resource' },
    ],
  },
  plugins: [
    new HtmlWebpackPlugin({
      template: path.join(root, 'web/index.html'),
      favicon: path.join(root, 'web/favicon.png'),
    }),
    new webpack.DefinePlugin({ __DEV__: JSON.stringify(true), 'process.env.NODE_ENV': JSON.stringify('development') }),
  ],
  // react-native-svg eski react-native-web sürümleri için bir yedek paketi try içinde arar; zararsız.
  ignoreWarnings: [{ module: /react-native-svg[\\/].*resolveAssetUri/ }],
  devServer: {
    port: 8081,
    hot: true,
    historyApiFallback: true,
    client: { overlay: { warnings: false } },
    // Backend'e giden istekler aynı kökten geçer: CORS gerekmez (/img, /library: karakter ve mekân resimleri)
    proxy: [{ context: ['/api', '/img', '/library'], target: 'http://localhost:8080' }],
  },
};
