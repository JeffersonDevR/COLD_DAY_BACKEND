import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { ApiConfig } from './api.config';
import { MockDbService } from './mock-db.service';
import {
  LiquidacionResponse,
  MedioPago,
} from '../models/common.models';
import {
  ComprobanteApiRequest,
  EnlaceArchivoApiResponse,
  LiquidacionApiResponse,
  RechazoLiquidacionApiRequest,
  RegistrarPagoApiRequest,
} from '../models/backend.dto';
import { environment } from '../environment/environment';
import { aLiquidacionResponse } from './backend.mappers';
import { Observable, of, throwError } from 'rxjs';
import { delay, map } from 'rxjs/operators';

@Injectable({
  providedIn: 'root'
})
export class LiquidacionApi {
  private readonly http = inject(HttpClient);
  private readonly apiConfig = inject(ApiConfig);
  private readonly mockDb = inject(MockDbService);

  getLiquidacionesPorTecnico(tecnicoId: string): Observable<LiquidacionResponse[]> {
    if (this.apiConfig.useMocks()) {
      const list = this.mockDb.liquidaciones().filter(l => l.tecnicoId === tecnicoId);
      return of(list).pipe(delay(200));
    }
    // GET /api/tecnicos/me/liquidaciones: el backend resuelve el técnico del JWT.
    return this.http
      .get<LiquidacionApiResponse[]>(this.apiConfig.url('/tecnicos/me/liquidaciones'))
      .pipe(map(list => list.map(aLiquidacionResponse)));
  }

  getLiquidacionesPendientesAdmin(): Observable<LiquidacionResponse[]> {
    if (this.apiConfig.useMocks()) {
      const list = this.mockDb
        .liquidaciones()
        .filter(l => l.estado === 'PENDIENTE_CONSIGNACION' || l.estado === 'EN_VERIFICACION');
      return of(list).pipe(delay(200));
    }
    return this.http
      .get<LiquidacionApiResponse[]>(this.apiConfig.url('/admin/liquidaciones/pendientes'))
      .pipe(map(list => list.map(aLiquidacionResponse)));
  }

  /**
   * GET /api/admin/liquidaciones/{id}/comprobante/archivo → enlace temporal (5 min) a la foto o PDF
   * de la consignación. Lo pide Contabilidad; el enlace no se guarda.
   */
  getArchivoComprobante(liquidacionId: string): Observable<EnlaceArchivoApiResponse> {
    if (this.apiConfig.useMocks()) {
      return throwError(() => new Error('Sin archivos en modo demo'));
    }
    return this.http.get<EnlaceArchivoApiResponse>(
      this.apiConfig.url(`/admin/liquidaciones/${liquidacionId}/comprobante/archivo`));
  }

  getTodasLiquidaciones(): Observable<LiquidacionResponse[]> {
    if (this.apiConfig.useMocks()) {
      return of(this.mockDb.liquidaciones()).pipe(delay(200));
    }
    return this.http
      .get<LiquidacionApiResponse[]>(this.apiConfig.url('/admin/liquidaciones'))
      .pipe(map(list => list.map(aLiquidacionResponse)));
  }

  subirComprobante(liqId: string, comprobanteUrl: string, referencia: string): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.subirComprobanteLiquidacion(liqId, comprobanteUrl, referencia);
      return of(undefined).pipe(delay(300));
    }
    // Pendiente(backend): el backend NO acepta `referencia`; solo persiste `comprobanteUrl`.
    const body: ComprobanteApiRequest = { receiptUrl: comprobanteUrl };
    return this.http.post<void>(this.apiConfig.url(`/liquidaciones/${liqId}/comprobante`), body);
  }

  /**
   * GET /api/liquidaciones/{id}/comprobante/archivo → enlace temporal (5 min) al comprobante de una
   * consignación **propia** (técnico asignado). 404 si no tiene archivo; el enlace no se guarda.
   */
  getMiArchivoComprobante(liquidacionId: string): Observable<EnlaceArchivoApiResponse> {
    if (this.apiConfig.useMocks()) {
      return throwError(() => new Error('Sin archivos en modo demo'));
    }
    return this.http.get<EnlaceArchivoApiResponse>(
      this.apiConfig.url(`/liquidaciones/${liquidacionId}/comprobante/archivo`));
  }

  /**
   * POST /api/liquidaciones/{id}/comprobante/archivo (multipart, parte `archivo`): foto o PDF de la
   * consignación. Se sube **antes** de enviar la referencia; el Content-Type lo fija el navegador.
   */
  subirArchivoComprobante(liqId: string, archivo: File): Observable<LiquidacionResponse> {
    if (this.apiConfig.useMocks()) {
      const existente = this.mockDb.liquidaciones().find(l => l.id === liqId);
      if (!existente) {
        return throwError(() => new Error('Liquidación no encontrada'));
      }
      const actualizada = { ...existente, tieneArchivo: true };
      this.mockDb.liquidaciones.update(list => list.map(l => (l.id === liqId ? actualizada : l)));
      return of(actualizada).pipe(delay(300));
    }
    const cuerpo = new FormData();
    cuerpo.append('archivo', archivo);
    return this.http
      .post<LiquidacionApiResponse>(this.apiConfig.url(`/liquidaciones/${liqId}/comprobante/archivo`), cuerpo)
      .pipe(map(aLiquidacionResponse));
  }

  aprobarLiquidacion(liqId: string): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.aprobarLiquidacion(liqId);
      return of(undefined).pipe(delay(300));
    }
    return this.http.post<void>(this.apiConfig.url(`/admin/liquidaciones/${liqId}/aprobar`), null);
  }

  rechazarLiquidacion(liqId: string, motivo: string): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.rechazarLiquidacion(liqId, motivo);
      return of(undefined).pipe(delay(300));
    }
    const body: RechazoLiquidacionApiRequest = { reason: motivo };
    return this.http.post<void>(this.apiConfig.url(`/admin/liquidaciones/${liqId}/rechazar`), body);
  }

  /** Retira una aprobación y vuelve a bloquear al técnico. */
  revocarLiquidacion(liqId: string, motivo: string): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.rechazarLiquidacion(liqId, motivo);
      return of(undefined).pipe(delay(300));
    }
    const body: RechazoLiquidacionApiRequest = { reason: motivo };
    return this.http.post<void>(this.apiConfig.url(`/admin/liquidaciones/${liqId}/revocar`), body);
  }

  /**
   * POST /api/liquidaciones/ot/{otId} con {montoCobrado, medioPago}.
   * Es el registro del recaudo del técnico (efectivo/transferencia) al cierre;
   * el backend exige `montoCobrado >= 0.01`.
   */
  registrarPago(
    otId: string,
    montoCobrado: number,
    medioPago: MedioPago
  ): Observable<LiquidacionResponse> {
    if (this.apiConfig.useMocks()) {
      const fecha = new Date().toISOString();
      const liquidacion: LiquidacionResponse = {
        id: `LIQ-${otId}`,
        otId,
        tecnicoId: `TEC-${otId}`,
        montoServicio: montoCobrado,
        comision: Math.round(montoCobrado * environment.commissionRate),
        estado: 'PENDIENTE_CONSIGNACION',
        medioPago,
        fechaRegistro: fecha,
        fechaCreacion: fecha,
      };
      return of(liquidacion).pipe(delay(300));
    }
    const body: RegistrarPagoApiRequest = { amountCharged: montoCobrado, paymentMethod: medioPago };
    return this.http
      .post<LiquidacionApiResponse>(this.apiConfig.url(`/liquidaciones/ot/${otId}`), body)
      .pipe(map(aLiquidacionResponse));
  }
}
