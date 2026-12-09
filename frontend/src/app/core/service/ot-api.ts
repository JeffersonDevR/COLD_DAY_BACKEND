import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { ApiConfig } from './api.config';
import { MockDbService } from './mock-db.service';
import {
  ActaGarantia,
  OtResponse,
  DiagnosticoRequest,
  MedioPago,
  ActorOt,
  HistorialOtItem,
  Point,
  TarifaEstimadaResponse,
} from '../models/common.models';
import {
  ActaGarantiaApiResponse,
  HistorialEstadoApiResponse,
  OtApiResponse,
  TarifaEstimadaApiResponse,
} from '../models/backend.dto';
import {
  aActaGarantia,
  aDiagnosticoApiRequest,
  aHistorialOtItem,
  aOtResponse,
  aTarifaEstimadaResponse,
} from './backend.mappers';
import { Observable, of, throwError } from 'rxjs';
import { catchError, delay, map } from 'rxjs/operators';
import { pendienteBackend } from '../errorStatus/pendiente-backend';
import { ApiHttpError } from '../alertas/api-http.error';

/** Un 404 en `tecnico-ubicacion` significa "todavía no hay posición", no un fallo. */
function esSinUbicacion(err: unknown): boolean {
  if (err instanceof ApiHttpError || err instanceof HttpErrorResponse) {
    return err.status === 404;
  }
  return false;
}

@Injectable({
  providedIn: 'root'
})
export class OtApi {
  private readonly http = inject(HttpClient);
  private readonly apiConfig = inject(ApiConfig);
  private readonly mockDb = inject(MockDbService);

  /** GET /api/ot/{id} → OtApiResponse traducido al modelo de vista. */
  getOtById(id: string): Observable<OtResponse | undefined> {
    if (this.apiConfig.useMocks()) {
      const ot = this.mockDb.ordenesTrabajo().find(o => o.id === id);
      return of(ot).pipe(delay(150));
    }
    return this.http.get<OtApiResponse>(this.apiConfig.url(`/ot/${id}`)).pipe(map(aOtResponse));
  }

  /**
   * POST /api/ot/tarifa/estimar {latitud, longitud} → estimación de la visita.
   * Es de solo lectura: no crea ni muta la OT. Fuera de rango llega con
   * `fueraDeRango = true` y `tarifa = null` (200, nunca error).
   */
  estimarTarifa(destino: Point): Observable<TarifaEstimadaResponse> {
    if (this.apiConfig.useMocks()) {
      return of(this.mockDb.estimarTarifa(destino)).pipe(delay(200));
    }
    return this.http
      .post<TarifaEstimadaApiResponse>(this.apiConfig.url('/ot/tarifa/estimar'), {
        latitud: destino.latitud,
        longitud: destino.longitud,
      })
      .pipe(map(aTarifaEstimadaResponse));
  }

  /** POST /api/ot/{otId}/iniciar-desplazamiento (sin cuerpo) → void. */
  iniciarDesplazamiento(otId: string): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.avanzarEstadoOt(otId, 'EN_CAMINO', 'TECNICO', 'Técnico ha iniciado desplazamiento hacia el domicilio');
      return of(undefined).pipe(delay(250));
    }
    return this.http.post<void>(this.apiConfig.url(`/ot/${otId}/iniciar-desplazamiento`), null);
  }

  /**
   * No-op documentado: el backend NO expone POST /api/ot/{id}/iniciar-diagnostico.
   * Pendiente(backend): la transición a EN_DIAGNOSTICO se alcanza al llamar a
   * `registrarDiagnostico` (POST /api/ot/{otId}/diagnostico).
   */
  iniciarDiagnostico(otId: string): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.avanzarEstadoOt(otId, 'EN_DIAGNOSTICO', 'TECNICO', 'Técnico se encuentra en sitio realizando diagnóstico inicial');
      return of(undefined).pipe(delay(250));
    }
    return pendienteBackend(
      'POST /api/ot/{id}/iniciar-diagnostico (la OT pasa a EN_DIAGNOSTICO al registrar el diagnóstico)',
    );
  }

  /** POST /api/ot/{otId}/diagnostico con el body normalizado al contrato del backend. */
  registrarDiagnostico(otId: string, diag: DiagnosticoRequest): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.registrarDiagnostico(otId, diag);
      return of(undefined).pipe(delay(350));
    }
    return this.http.post<void>(this.apiConfig.url(`/ot/${otId}/diagnostico`), aDiagnosticoApiRequest(diag));
  }

  /**
   * POST /api/ot/{otId}/finalizar (sin body; el backend lo ignora).
   * Pendiente(backend): el cobro real (efectivo/transferencia) se registra en
   * POST /api/liquidaciones/ot/{otId} con {montoCobrado, medioPago} (ver
   * LiquidacionApi.registrarPago); `firmaDataUrl` no tiene soporte en el backend.
   */
  finalizarOt(otId: string, medioPago: MedioPago, firmaDataUrl?: string): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.finalizarOtConPago(otId, medioPago, firmaDataUrl);
      return of(undefined).pipe(delay(400));
    }
    return this.http.post<void>(this.apiConfig.url(`/ot/${otId}/finalizar`), null);
  }

  /** POST /api/ot/{otId}/cancelar con {motivo}; el actor lo resuelve el backend del principal. */
  cancelarOt(otId: string, motivo: string, actor: ActorOt): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.cancelarOt(otId, motivo, actor);
      return of(undefined).pipe(delay(300));
    }
    return this.http.post<void>(this.apiConfig.url(`/ot/${otId}/cancelar`), { reason: motivo });
  }

  /**
   * GET /api/ot/{otId}/tecnico-ubicacion → última posición del técnico asignado.
   *
   * El 404 es el único "sin dato" honesto: todavía no hay posición reportada.
   * Un 401/403/5xx o una caída de red NO son ausencia de ubicación y se
   * propagan: tragarlos convertía una sesión vencida o un backend caído en un
   * mapa vacío que parecía normal.
   */
  getTecnicoUbicacion(otId: string): Observable<Point | null> {
    if (this.apiConfig.useMocks()) {
      const ot = this.mockDb.ordenesTrabajo().find(o => o.id === otId);
      if (!ot?.punto) {
        return of(null).pipe(delay(150));
      }
      // Simula un técnico acercándose desde el norte del punto de servicio.
      return of({ latitud: ot.punto.latitud + 0.012, longitud: ot.punto.longitud + 0.008 }).pipe(delay(200));
    }
    return this.http
      .get<{ latitud: number; longitud: number }>(this.apiConfig.url(`/ot/${otId}/tecnico-ubicacion`))
      .pipe(
        map((ubicacion) => ({ latitud: ubicacion.latitud, longitud: ubicacion.longitud })),
        catchError((err: unknown) => (esSinUbicacion(err) ? of(null) : throwError(() => err))),
      );
  }

  /** GET /api/ot/{otId}/historial → HistorialEstadoApiResponse[] traducido al modelo de vista. */
  /**
   * POST /api/ot/{otId}/acta — firma el acta de garantía de 90 días (Ley 1480).
   *
   * `firmaDataUrl` es el <canvas> exportado con `toDataURL`, base64 incluido.
   * El backend acota la firma en 1.048.576 caracteres (Ot.MAX_FIRMA_ACTA_CHARS):
   * un trazo sobre el canvas de 480x140 pesa pocos KB como PNG, así que el
   * límite descarta cargas que no son una firma en vez de hurtingar tinta real.
   *
   * El código de verificación lo emite el SERVIDOR y vuelve en la respuesta.
   * El cliente no lo calcula: derivarlo del id de la OT lo haría
   * reproducible por cualquiera que pueda leer la orden.
   */
  firmarActaGarantia(otId: string, firmaDataUrl: string): Observable<ActaGarantia> {
    if (this.apiConfig.useMocks()) {
      return this.mockDb.firmarActaGarantia(otId, firmaDataUrl).pipe(delay(350));
    }
    return this.http
      .post<ActaGarantiaApiResponse>(this.apiConfig.url(`/ot/${otId}/acta`), { firmaDataUrl })
      .pipe(map(aActaGarantia));
  }

  getHistorial(otId: string): Observable<HistorialOtItem[]> {
    if (this.apiConfig.useMocks()) {
      // El mock DB no mantiene historial de estados.
      return of([]).pipe(delay(150));
    }
    return this.http
      .get<HistorialEstadoApiResponse[]>(this.apiConfig.url(`/ot/${otId}/historial`))
      .pipe(map(list => list.map(aHistorialOtItem)));
  }
}
