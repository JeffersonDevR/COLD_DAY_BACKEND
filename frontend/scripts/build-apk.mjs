// Genera el APK de depuración: wrapper multiplataforma sobre Gradle.
//
// El APK NO sale de `ng build`: Angular produce el bundle web y Capacitor lo
// copia al proyecto Android (`cap sync`); Gradle es quien empaqueta. Este script
// existe para que `npm run mobile:apk` funcione igual en Windows y en Linux/CI.
//
// Requisitos: Android SDK (sdk.dir en android/local.properties) y JDK 21+.
import { spawnSync } from 'node:child_process';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const androidDir = resolve(here, '..', 'android');

if (!existsSync(androidDir)) {
  console.error(
    '[apk] No existe frontend/android. Generá la plataforma con:\n  npx cap add android',
  );
  process.exit(1);
}
const localProperties = resolve(androidDir, 'local.properties');
if (!existsSync(localProperties)) {
  console.error(
    '[apk] Falta android/local.properties con sdk.dir. Copiá la ruta del SDK de Android\n' +
      '     (Android Studio → SDK Manager) o pasala con ANDROID_HOME.',
  );
  process.exit(1);
}

// Gradle lee local.properties como ISO-8859-1: un BOM UTF-8 se vuelve parte del
// nombre de la clave (`\uFEFFsdk.dir`) y el build falla con "SDK location not
// found" aunque el SDK esté instalado. Pasa cuando alguien crea el archivo con
// PowerShell. Se corrige en el momento en vez de dejar el error opaco.
const crudo = readFileSync(localProperties, 'utf8');
if (crudo.charCodeAt(0) === 0xfeff) {
  writeFileSync(localProperties, crudo.replace(/^\uFEFF/, ''), 'utf8');
  console.warn('[apk] android/local.properties tenía BOM; se reescribió sin BOM.');
}

const esWindows = process.platform === 'win32';
const tarea = process.argv[2] === 'bundle' ? 'bundleRelease' : 'assembleDebug';

function readEnvOrigin(envPath) {
  if (!existsSync(envPath)) {
    return '';
  }
  for (const line of readFileSync(envPath, 'utf8').split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) continue;
    const eq = trimmed.indexOf('=');
    if (eq === -1) continue;
    if (trimmed.slice(0, eq).trim() === 'MOBILE_API_ORIGIN') {
      return trimmed.slice(eq + 1).trim();
    }
  }
  return '';
}

const mobileOrigin = String(
  process.env.MOBILE_API_ORIGIN || readEnvOrigin(resolve(here, '..', '.env')) || '',
).trim();
const esLocalhost = /^https?:\/\/(localhost|127\.0\.0\.1|10\.0\.2\.2|\[::1\])(?::\d+)?$/i.test(
  mobileOrigin.replace(/\/+$/, ''),
);

if (tarea === 'bundleRelease' && (!mobileOrigin || esLocalhost)) {
  console.error(
    `[apk] ERROR: bundleRelease requiere MOBILE_API_ORIGIN apuntando a un servidor público (actual: "${mobileOrigin || 'vacío'}").`,
  );
  process.exit(1);
}
if (tarea === 'assembleDebug' && esLocalhost) {
  console.warn(
    `[apk] AVISO: MOBILE_API_ORIGIN apunta a origen local (${mobileOrigin}); útil solo para pruebas de depuración.`,
  );
}

// En Windows un `.bat` necesita cmd.exe; se invoca explícitamente en vez de
// `shell: true` con argumentos (que Node marca como inseguro).
const resultado = esWindows
  ? spawnSync('cmd.exe', ['/c', 'gradlew.bat', tarea], { cwd: androidDir, stdio: 'inherit' })
  : spawnSync('./gradlew', [tarea], { cwd: androidDir, stdio: 'inherit' });

if (resultado.status !== 0) {
  console.error(`[apk] Gradle falló ejecutando ${tarea} (código ${resultado.status}).`);
  process.exit(resultado.status ?? 1);
}

const tieneFirma =
  existsSync(resolve(androidDir, 'keystore.properties')) ||
  Boolean(
    process.env.ANDROID_KEYSTORE_PATH &&
      process.env.ANDROID_KEYSTORE_PASSWORD &&
      process.env.ANDROID_KEY_ALIAS &&
      process.env.ANDROID_KEY_PASSWORD,
  );

console.log(
  tarea === 'bundleRelease'
    ? tieneFirma
      ? '[apk] AAB firmado en android/app/build/outputs/bundle/release/app-release.aab'
      : '[apk] AAB sin firmar en android/app/build/outputs/bundle/release/app-release.aab (configura keystore.properties o ANDROID_KEYSTORE_* para Play Store).'
    : '[apk] APK de depuración en android/app/build/outputs/apk/debug/app-debug.apk',
);
