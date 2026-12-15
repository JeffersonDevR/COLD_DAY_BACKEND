import { Injectable, InjectionToken, inject } from '@angular/core';
import { Capacitor } from '@capacitor/core';
import { Geolocation } from '@capacitor/geolocation';
import { Observable, defer, from } from 'rxjs';
import { Point } from '@core/models/common.models';
import {
  GeolocationService,
  MENSAJE_GPS_APAGADO,
  MENSAJE_PERMISO_DENEGADO_NATIVO,
  MENSAJE_TIEMPO_AGOTADO,
  MENSAJE_UBICACION_DESCONOCIDA,
} from '@core/service/geolocation.service';

export const GPS_DISCLOSURE_HANDLER = new InjectionToken<() => Promise<boolean>>('GPS_DISCLOSURE_HANDLER');

/**
 * Traduce un error del plugin de Capacitor (códigos propios, mensajes en inglés)
 * a las causas conocidas del servicio web. Se reconoce por el texto porque el
 * plugin no usa los códigos 1/2/3 del navegador; lo que no se reconoce queda
 * como «desconocido», sin afirmar un motivo que no consta.
 */
export function errorDeUbicacionNativa(error: unknown): Error {
  const texto = String((error as { message?: unknown } | null)?.message ?? error ?? '').toLowerCase();
  if (/not enabled|disabled|unavailable|apagad/.test(texto)) return new Error(MENSAJE_GPS_APAGADO);
  if (/denied|permission|permiso/.test(texto)) return new Error(MENSAJE_PERMISO_DENEGADO_NATIVO);
  if (/timeout|timed out|tiempo/.test(texto)) return new Error(MENSAJE_TIEMPO_AGOTADO);
  return new Error(MENSAJE_UBICACION_DESCONOCIDA);
}

/**
 * Geolocalización de la app móvil: un solo camino para la posición puntual y para
 * el reporte continuo del técnico.
 *
 * En nativo usa el plugin de Capacitor: pide el permiso al sistema y devuelve la
 * posición con el mismo contrato (`Observable<Point>`) que el servicio web, así
 * las pantallas no cambian. Reemplaza a `GeolocationService` en la app móvil
 * (`app.config.ts`). En `ng serve mobile` (web) delega en el navegador.
 */
@Injectable({ providedIn: 'root' })
export class MobileGeolocationService extends GeolocationService {
  private readonly gpsDisclosure = inject(GPS_DISCLOSURE_HANDLER, { optional: true });

  override obtenerPosicion(opciones?: PositionOptions): Observable<Point> {
    if (!Capacitor.isNativePlatform()) {
      return super.obtenerPosicion(opciones);
    }
    return defer(() => from(this.obtenerNativa()));
  }

  override vigilarPosicion(opciones?: PositionOptions): Observable<Point> {
    if (!Capacitor.isNativePlatform()) {
      return super.vigilarPosicion(opciones);
    }
    return new Observable<Point>((suscriptor) => {
      let cerrado = false;
      let idVigilancia: string | null = null;

      (this.gpsDisclosure ? this.gpsDisclosure() : Promise.resolve(true))
        .then((aceptado) => {
          if (!aceptado) {
            throw new Error(MENSAJE_PERMISO_DENEGADO_NATIVO);
          }
          return this.asegurarPermiso();
        })
        .then(() =>
          Geolocation.watchPosition(
            { enableHighAccuracy: true, timeout: 15_000, maximumAge: 10_000, ...opciones },
            (posicion, error) => {
              if (error || !posicion) {
                suscriptor.error(errorDeUbicacionNativa(error));
                return;
              }
              suscriptor.next({ latitud: posicion.coords.latitude, longitud: posicion.coords.longitude });
            },
          ),
        )
        .then((id) => {
          if (cerrado) {
            void Geolocation.clearWatch({ id });
          } else {
            idVigilancia = id;
          }
        })
        .catch((error: unknown) => suscriptor.error(errorDeUbicacionNativa(error)));

      return () => {
        cerrado = true;
        if (idVigilancia !== null) {
          void Geolocation.clearWatch({ id: idVigilancia });
        }
      };
    });
  }

  /** Pide el permiso si falta; con la ubicación «aproximada» alcanza. */
  private async asegurarPermiso(): Promise<void> {
    const concedido = (p: { location: string; coarseLocation?: string }) =>
      p.location === 'granted' || p.coarseLocation === 'granted';
    try {
      if (concedido(await Geolocation.checkPermissions())) return;
      if (concedido(await Geolocation.requestPermissions())) return;
    } catch (error) {
      throw errorDeUbicacionNativa(error);
    }
    throw new Error(MENSAJE_PERMISO_DENEGADO_NATIVO);
  }

  private async obtenerNativa(): Promise<Point> {
    await this.asegurarPermiso();
    try {
      return await this.leer({ enableHighAccuracy: true, timeout: 10_000 });
    } catch (error) {
      const traducido = errorDeUbicacionNativa(error);
      if (traducido.message !== MENSAJE_TIEMPO_AGOTADO) throw traducido;
    }
    // Sin vista al cielo el GPS tarda: se reintenta con la red y una posición reciente.
    try {
      return await this.leer({ enableHighAccuracy: false, timeout: 15_000, maximumAge: 60_000 });
    } catch (error) {
      throw errorDeUbicacionNativa(error);
    }
  }

  private async leer(opciones: { enableHighAccuracy: boolean; timeout: number; maximumAge?: number }): Promise<Point> {
    const posicion = await Geolocation.getCurrentPosition(opciones);
    return { latitud: posicion.coords.latitude, longitud: posicion.coords.longitude };
  }
}
