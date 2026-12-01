// Genera src/app/core/environment/maps-key.ts a partir de MAPBOX_BROWSER_TOKEN.
// Fuente del token (en orden): variable de entorno -> frontend/.env.
// El archivo generado está en .gitignore: el token NUNCA se versiona.
//
// El token que viaja al navegador debe ser el token PUBLICO (pk.*), restringido por
// URL en Mapbox. Un token secreto (sk.*) no debe llegar nunca al bundle público.
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, '..');

function readEnvFile(path) {
  if (!existsSync(path)) {
    return {};
  }
  const out = {};
  for (const line of readFileSync(path, 'utf8').split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) {
      continue;
    }
    const eq = trimmed.indexOf('=');
    if (eq === -1) {
      continue;
    }
    const name = trimmed.slice(0, eq).trim();
    let value = trimmed.slice(eq + 1).trim();
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    }
    out[name] = value;
  }
  return out;
}

const fileEnv = readEnvFile(resolve(root, '.env'));
const token = String(process.env.MAPBOX_BROWSER_TOKEN || fileEnv.MAPBOX_BROWSER_TOKEN || '').trim();

if (token.startsWith('sk.')) {
  console.error(
    '[maps-key] ERROR: MAPBOX_BROWSER_TOKEN es un token secreto (sk.*). ' +
      'Usa un token publico (pk.*) restringido por URL: el bundle del navegador es publico.',
  );
  process.exit(1);
}
const escaped = token.replace(/\\/g, '\\\\').replace(/'/g, "\\'");

const target = resolve(root, 'src/app/core/environment/maps-key.ts');
const content =
  '// ARCHIVO GENERADO por scripts/generate-maps-key.mjs — NO editar ni commitear.\n' +
  '// El token se inyecta en build desde MAPBOX_BROWSER_TOKEN (frontend/.env o variable de entorno).\n' +
  `export const MAPBOX_TOKEN = '${escaped}';\n`;

writeFileSync(target, content, 'utf8');
console.log(
  `[maps-key] ${token ? 'token inyectado' : 'sin token (se compila vacío)'} -> src/app/core/environment/maps-key.ts`,
);
