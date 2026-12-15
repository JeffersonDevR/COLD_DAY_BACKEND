import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiConfig } from './api.config';

export type TipoPqrs = 'PETICION' | 'QUEJA' | 'RECLAMO' | 'SUGERENCIA';
export type EstadoPqrs = 'ABIERTA' | 'EN_TRAMITE' | 'RESUELTA';

export interface RadicarPqrsPayload {
  readonly otId?: string | null;
  readonly tipo: TipoPqrs;
  readonly descripcion: string;
}

export interface SolicitudPqrsDto {
  readonly id: string;
  readonly numeroRadicado: string;
  readonly otId?: string | null;
  readonly tipo: TipoPqrs;
  readonly descripcion: string;
  readonly estado: EstadoPqrs;
  readonly fechaCreacionUtc: string;
  readonly fechaLimiteRespuestaUtc: string;
}

@Injectable({ providedIn: 'root' })
export class PqrsApi {
  private readonly http = inject(HttpClient);
  private readonly api = inject(ApiConfig);

  radicar(payload: RadicarPqrsPayload): Observable<SolicitudPqrsDto> {
    return this.http.post<SolicitudPqrsDto>(this.api.url('/pqrs'), payload);
  }

  consultar(numeroRadicado: string): Observable<SolicitudPqrsDto> {
    return this.http.get<SolicitudPqrsDto>(this.api.url(`/pqrs/${encodeURIComponent(numeroRadicado.trim())}`));
  }
}
