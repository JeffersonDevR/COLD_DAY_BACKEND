import { Signal, signal } from '@angular/core';
import { Observable, finalize } from 'rxjs';

export const MENSAJE_ARCHIVO_ERROR = 'No pudimos abrir el archivo. Inténtalo de nuevo.';
export const MENSAJE_VENTANA_BLOQUEADA = 'Tu navegador bloqueó la ventana. Permite las ventanas emergentes para este sitio.';

/** Lo mínimo que usamos de la pestaña que abrimos (permite probarlo sin un navegador real). */
export interface VentanaAbierta {
  location: { href: string };
  opener: unknown;
  close(): void;
}

export interface AbridorArchivos {
  /** Claves cuyo enlace está en camino: sirve para deshabilitar el botón y evitar el doble clic. */
  readonly abriendo: Signal<ReadonlySet<string>>;
  /** Abre la pestaña en el clic y le asigna el enlace temporal cuando llega. */
  abrir(clave: string, obtener: () => Observable<{ url: string }>): void;
}

/**
 * Abre un archivo con enlace temporal. La pestaña se abre **en el clic** (el navegador solo
 * permite ventanas nuevas como respuesta directa a un gesto del usuario) y el enlace se
 * asigna después, cuando el backend lo entrega. El enlace nunca se guarda ni se registra.
 */
export function crearAbridorArchivos(
  avisar: (mensaje: string) => void,
  abrirVentana: () => VentanaAbierta | null = () => window.open('', '_blank'),
): AbridorArchivos {
  const abriendo = signal<ReadonlySet<string>>(new Set());
  const marcar = (clave: string, activo: boolean) =>
    abriendo.update((actual) => {
      const siguiente = new Set(actual);
      if (activo) siguiente.add(clave);
      else siguiente.delete(clave);
      return siguiente;
    });

  return {
    abriendo: abriendo.asReadonly(),
    abrir(clave, obtener) {
      if (abriendo().has(clave)) return;
      const ventana = abrirVentana();
      if (!ventana) {
        avisar(MENSAJE_VENTANA_BLOQUEADA);
        return;
      }
      // La pestaña en blanco no debe poder controlar a esta (tabnabbing) cuando cargue otro sitio.
      ventana.opener = null;
      marcar(clave, true);
      obtener()
        .pipe(finalize(() => marcar(clave, false)))
        .subscribe({
          next: ({ url }) => {
            ventana.location.href = url;
          },
          error: () => {
            ventana.close();
            avisar(MENSAJE_ARCHIVO_ERROR);
          },
        });
    },
  };
}
