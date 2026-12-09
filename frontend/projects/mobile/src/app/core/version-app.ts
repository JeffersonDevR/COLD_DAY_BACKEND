import { InjectionToken } from '@angular/core';
import { App } from '@capacitor/app';
import { Capacitor } from '@capacitor/core';

/**
 * Versión del paquete instalado, como `1.2 (3)`: `versionName` (`versionCode`) de
 * `android/app/build.gradle`. En el navegador no hay paquete y devuelve `null`.
 */
export const LEER_VERSION = new InjectionToken<() => Promise<string | null>>('LEER_VERSION', {
  providedIn: 'root',
  factory: () => async () => {
    if (!Capacitor.isNativePlatform()) return null;
    try {
      const { version, build } = await App.getInfo();
      return `${version} (${build})`;
    } catch {
      return null;
    }
  },
});
