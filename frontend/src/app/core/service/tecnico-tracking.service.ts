import { Injectable, inject, signal } from '@angular/core';
import { EMPTY, Subscription, switchMap, throttleTime } from 'rxjs';
import { ApiHttpError } from '../alertas/api-http.error';
import { GeolocationService, mensajeErrorGeolocation } from './geolocation.service';
import { Point } from '../models/common.models';
import { TecnicosApi } from './tecnicos-api';
import { visibleTabChanges } from './visible-tab-polling';

/**
 * Publica la ubicación del técnico autenticado mientras el servicio está activo.
 *
 * Usa `watchPosition` del navegador y empuja `PUT /api/tecnicos/me/ubicacion`
 * con un throttle, de modo que el cliente pueda seguir el desplazamiento.
 * El backend desactiva el tracking por su cuenta al llegar a estados terminales.
 */
@Injectable({
  providedIn: 'root',
})
export class TecnicoTrackingService {
  private readonly geo = inject(GeolocationService);
  private readonly tecnicosApi = inject(TecnicosApi);

  private suscripcion: Subscription | null = null;

  readonly activo = signal<boolean>(false);
  readonly ultimaPosicion = signal<Point | null>(null);
  /**
   * Motivo legible (en español) por el que el tracking NO está reportando.
   * `null` significa que no hay un problema conocido: o está reportando, o
   * simplemente no se ha iniciado.
   */
  readonly motivo = signal<string | null>(null);

  /**
   * Empieza a publicar la posición. El watch SOLO está suscripto con la pestaña
   * visible: en segundo plano no hay usuario mirando el mapa y mantener el GPS
   * encendido gasta batería y datos sin que nadie vea el resultado. Al volver a
   * la pestaña arranca un watch nuevo, así que la primera posición reportada es
   * fresca y no la que quedó congelada al ocultarla.
   */
  iniciar(intervaloMs = 15000): void {
    if (this.suscripcion) {
      return;
    }
    if (!this.geo.disponible) {
      // Mismo mensaje que usa GeolocationService cuando el navegador no la soporta.
      this.motivo.set('La geolocalización no está disponible en este navegador.');
      return;
    }
    // Nuevo intento limpio: descarta un motivo de fallo anterior.
    this.motivo.set(null);
    this.activo.set(true);
    this.suscripcion = visibleTabChanges()
      .pipe(
        switchMap((visible) =>
          visible
            ? this.geo
                .vigilarPosicion()
                .pipe(throttleTime(intervaloMs, undefined, { leading: true, trailing: true }))
            : EMPTY,
        ),
      )
      .subscribe({
        next: (punto) => this.emitir(punto),
        error: (err: unknown) => {
          // Un error del watch (permiso denegado, sin señal, timeout) corta la
          // suscripción. `detener()` limpia el motivo, así que se restaura
          // después para que la UI pueda explicar por qué ya no se reporta.
          // La causa la traduce GeolocationService: el mensaje crudo del
          // navegador (en inglés) nunca llega a la pantalla.
          this.detener();
          this.motivo.set(mensajeErrorGeolocation(err));
        },
      });
  }

  /**
   * Detiene el tracking de forma intencional. Limpia `motivo` porque una parada
   * pedida por la aplicación no es un fallo; si el objetivo fuera conservarlo,
   * el llamador debería restaurarlo tras `detener()` (como hace el handler de error).
   */
  detener(): void {
    this.suscripcion?.unsubscribe();
    this.suscripcion = null;
    this.activo.set(false);
    this.motivo.set(null);
  }

  private emitir(punto: Point): void {
    this.ultimaPosicion.set(punto);
    // Posición recibida y válida: ya no hay motivo que mostrar.
    this.motivo.set(null);
    this.tecnicosApi
      .actualizarUbicacion({ latitude: punto.latitud, longitude: punto.longitud })
      .subscribe({
        error: (err: unknown) => {
          // 404: la cuenta no tiene un perfil de técnico activo. Reintentar en
          // cada tick solo repite el mismo fallo, así que se detiene y se explica.
          if (err instanceof ApiHttpError && err.status === 404) {
            this.detener();
            this.motivo.set(
              'Tu cuenta no tiene un perfil de técnico activo, así que no podemos reportar tu ubicación.',
            );
            return;
          }
          // Cualquier otro fallo es puntual (sin conexión o servidor caído): el
          // watch sigue vivo y se reintenta en el próximo tick. Un error del
          // propio watch es distinto: corta la suscripción y detiene el tracking.
        },
      });
  }
}
