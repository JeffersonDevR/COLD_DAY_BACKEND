import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { API_ORIGIN } from '@core/service/api.config';
import { LEER_VERSION } from './version-app';

/**
 * Compilacion (`versionCode`) del APK instalado. El backend la compara con
 * `app.min-build` y responde 426 a las instalaciones viejas, que no se
 * actualizan solas. En el navegador queda `null` y no se envia nada.
 */
let build: string | null = null;

export function extraerBuild(version: string | null): string | null {
  const m = /\((\d+)\)\s*$/.exec(version ?? '');
  return m ? m[1] : null;
}

export async function inicializarBuild(leer: () => Promise<string | null>): Promise<void> {
  build = extraerBuild(await leer().catch(() => null));
}

export const appBuildInterceptor: HttpInterceptorFn = (req, next) => {
  const propia = `${inject(API_ORIGIN)}/api/`;
  if (build && req.url.startsWith(propia)) {
    return next(req.clone({ setHeaders: { 'X-App-Build': build } }));
  }
  return next(req);
};

export function leerVersionInyectada(): () => Promise<string | null> {
  return inject(LEER_VERSION);
}
