/**
 * Bağlı her Android cihaz/emülatörde localhost:8080 (backend) ve 8081 (Metro) adreslerini
 * bilgisayara yönlendirir. Böylece uygulama src/config.ts'teki http://localhost:8080 adresiyle
 * hem emülatörde hem USB ile bağlı telefonda backend'e ulaşır.
 *
 * Yönlendirme emülatör/telefon yeniden başlayınca silinir; `npm run android` bunu her seferinde kurar.
 * adb bulunamazsa ya da cihaz yoksa hata vermeden geçer (run-android emülatörü kendisi açabilir).
 */
const { execFileSync } = require('child_process');
const fs = require('fs');
const path = require('path');

const PORTS = [8080, 8081];

function findAdb() {
  const exe = process.platform === 'win32' ? 'adb.exe' : 'adb';
  const sdkRoots = [
    process.env.ANDROID_HOME,
    process.env.ANDROID_SDK_ROOT,
    process.env.LOCALAPPDATA && path.join(process.env.LOCALAPPDATA, 'Android', 'Sdk'),
    process.env.HOME && path.join(process.env.HOME, 'Library', 'Android', 'sdk'),
    process.env.HOME && path.join(process.env.HOME, 'Android', 'Sdk'),
  ].filter(Boolean);
  for (const root of sdkRoots) {
    const candidate = path.join(root, 'platform-tools', exe);
    if (fs.existsSync(candidate)) return candidate;
  }
  return 'adb'; // PATH üzerinde olabilir
}

function run(adb, args) {
  return execFileSync(adb, args, { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] });
}

function main() {
  const adb = findAdb();
  let devices;
  try {
    devices = run(adb, ['devices'])
      .split(/\r?\n/)
      .slice(1)
      .map(line => line.trim().split(/\s+/))
      .filter(([serial, state]) => serial && state === 'device')
      .map(([serial]) => serial);
  } catch {
    console.log('[adb-reverse] adb bulunamadı; yönlendirme atlandı.');
    return;
  }
  if (devices.length === 0) {
    console.log('[adb-reverse] Bağlı cihaz yok; yönlendirme atlandı.');
    return;
  }
  for (const serial of devices) {
    for (const port of PORTS) {
      try {
        run(adb, ['-s', serial, 'reverse', `tcp:${port}`, `tcp:${port}`]);
      } catch (e) {
        console.log(`[adb-reverse] ${serial} tcp:${port} yönlendirilemedi: ${String(e.stderr || e.message).trim()}`);
      }
    }
    console.log(`[adb-reverse] ${serial}: localhost:${PORTS.join(', localhost:')} → bilgisayar`);
  }
}

main();
