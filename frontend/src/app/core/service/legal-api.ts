import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiConfig } from './api.config';

export type RolLegal = 'CLIENTE' | 'TECNICO' | 'PROVEEDOR';

export type TipoDocumentoLegal =
  | 'TERMINOS_CONDICIONES'
  | 'POLITICA_PRIVACIDAD'
  | 'CONTRATO_MANDATO_TECNICO'
  | 'CONTRATO_MANDATO_PROVEEDOR'
  | 'COMUNICACIONES_COMERCIALES';

export interface DocumentoLegalDto {
  readonly id: string;
  readonly tipo: TipoDocumentoLegal;
  readonly version: string;
  readonly titulo: string;
  readonly urlPublica: string;
  readonly contenidoHashSha256: string;
  readonly obligatorio: boolean;
  readonly vigenteDesde: string;
}

export interface EstadoConsentimientoDto {
  readonly alDia: boolean;
  readonly documentosPendientes: readonly DocumentoLegalDto[];
}

export interface ConsentimientoItemPayload {
  readonly documentoLegalId: string;
  readonly aceptado: boolean;
}

export interface ConsentimientoRegistradoDto {
  readonly id: string;
  readonly documentoLegalId: string;
  readonly tipoDocumento: TipoDocumentoLegal;
  readonly versionAceptada: string;
  readonly aceptado: boolean;
  readonly fechaHoraUtc: string;
}

@Injectable({ providedIn: 'root' })
export class LegalApi {
  private readonly http = inject(HttpClient);
  private readonly api = inject(ApiConfig);

  obtenerDocumentosVigentes(rol: RolLegal): Observable<readonly DocumentoLegalDto[]> {
    const params = new HttpParams().set('rol', rol);
    return this.http.get<readonly DocumentoLegalDto[]>(this.api.url('/legal/documentos-vigentes'), { params });
  }

  consultarEstadoConsentimiento(): Observable<EstadoConsentimientoDto> {
    return this.http.get<EstadoConsentimientoDto>(this.api.url('/legal/estado-consentimiento'));
  }

  registrarConsentimientos(
    consentimientos: readonly ConsentimientoItemPayload[],
    dispositivoId?: string,
  ): Observable<readonly ConsentimientoRegistradoDto[]> {
    return this.http.post<readonly ConsentimientoRegistradoDto[]>(this.api.url('/legal/consentimientos'), {
      consentimientos,
      dispositivoId: dispositivoId ?? null,
    });
  }

  eliminarMiCuenta(): Observable<void> {
    return this.http.delete<void>(this.api.url('/usuarios/mi-cuenta'), {
      body: { confirmado: true },
    });
  }
}
