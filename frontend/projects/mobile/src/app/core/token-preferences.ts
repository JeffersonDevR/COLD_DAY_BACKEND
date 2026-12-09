import { Injectable } from '@angular/core';
import { Preferences } from '@capacitor/preferences';
import { PersistenciaToken } from '@core/service/token-persistencia';
import { REFRESH_KEY, TOKEN_KEY } from '@core/service/token-storage.service';

/**
 * Espejo del token en Capacitor Preferences.
 *
 * localStorage dentro del WebView puede perderse (limpieza de almacenamiento,
 * reinstalación). Preferences queda en el almacenamiento nativo de la app, así
 * que la sesión sobrevive. No es cifrado: el token sigue siendo un JWT de corta
 * vida y el cifrado real (Keychain/Keystore) exige un plugin nativo adicional y queda pendiente. Mientras tanto `allowBackup=false` en el manifest evita que el token salga en copias de seguridad de Android.
 */
@Injectable()
export class PreferencesTokenPersistence implements PersistenciaToken {
  guardar(token: string | null): void {
    void (token
      ? Preferences.set({ key: TOKEN_KEY, value: token })
      : Preferences.remove({ key: TOKEN_KEY }));
  }

  guardarRefresh(token: string | null): void {
    void (token
      ? Preferences.set({ key: REFRESH_KEY, value: token })
      : Preferences.remove({ key: REFRESH_KEY }));
  }
}

/**
 * Copia el token de Preferences a localStorage antes de arrancar Angular.
 *
 * Se hace una sola vez, en `main.ts`, porque `TokenStorageService` es síncrono y
 * toda la app (guards incluidos) lo consulta en el arranque.
 */
export async function hidratarTokenDesdePreferences(): Promise<void> {
  try {
    const { value } = await Preferences.get({ key: TOKEN_KEY });
    if (!value) return;

    if (typeof localStorage !== 'undefined' && localStorage.getItem(TOKEN_KEY) !== value) {
      localStorage.setItem(TOKEN_KEY, value);
    }

    const refresh = await Preferences.get({ key: REFRESH_KEY });
    if (refresh.value && typeof localStorage !== 'undefined') {
      localStorage.setItem(REFRESH_KEY, refresh.value);
    }
  } catch {
    // Sin Preferences (web/SSR): localStorage sigue siendo la única fuente.
  }
}
