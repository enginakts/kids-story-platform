/**
 * `npm run android`: önce yönlendirmeyi kurar, uygulamayı derleyip açar, sonra yönlendirmeyi
 * yeniden kurar (run-android emülatörü kendisi açtıysa ilk adımda cihaz yoktu).
 * Ek seçenekler react-native run-android'e geçer: `npm run android -- --active-arch-only`.
 */
const { spawnSync } = require('child_process');
const path = require('path');

const reverse = () =>
  spawnSync(process.execPath, [path.join(__dirname, 'adb-reverse.js')], { stdio: 'inherit' });

reverse();
const result = spawnSync('npx', ['react-native', 'run-android', ...process.argv.slice(2)], {
  stdio: 'inherit',
  shell: process.platform === 'win32',
});
reverse();
process.exit(result.status ?? 1);
