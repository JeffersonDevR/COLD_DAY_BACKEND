import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiConfig } from './api.config';

export type TipoPago = 'VISITA' | 'SALDO';
export type EstadoPago = 'PENDIENTE' | 'APROBADO' | 'RECHAZADO' | 'ANULADO' | 'REEMBOLSADO';

export interface IniciarPagoPayload {
  readonly otId: string;
  readonly tipo: TipoPago;
  readonly monto: number;
  readonly idempotencyKey: string;
  readonly urlRetorno?: string;
}

export interface PagoIniciadoDto {
  readonly id: string;
  readonly otId: string;
  readonly tipo: TipoPago;
  readonly pasarela: string;
  readonly referenciaExterna: string;
  readonly monto: number;
  readonly valorBase: number;
  readonly valorImpuestos: number;
  readonly valorComisionPlataforma: number;
  readonly valorTotal: number;
  readonly moneda: string;
  readonly estado: EstadoPago;
  readonly checkoutUrl: string | null;
  readonly creadoEn: string;
}

@Injectable({ providedIn: 'root' })
export class PagosApi {
  private readonly http = inject(HttpClient);
  private readonly api = inject(ApiConfig);

  iniciarPago(payload: IniciarPagoPayload): Observable<PagoIniciadoDto> {
    return this.http.post<PagoIniciadoDto>(this.api.url('/pagos/iniciar'), payload);
  }

  listarPorOt(otId: string): Observable<readonly PagoIniciadoDto[]> {
    return this.http.get<readonly PagoIniciadoDto[]>(this.api.url(`/pagos/ot/${encodeURIComponent(otId)}`));
  }
}
