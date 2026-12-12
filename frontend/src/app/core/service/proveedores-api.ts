import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { ApiConfig } from './api.config';
import { MockDbService } from './mock-db.service';
import {
  IncumplimientoInsumo,
  DocumentoProveedorResponse,
  OfertaInsumoResponse,
  ProveedorRequest,
  ProveedorResponse,
  SolicitudInsumoResponse,
} from '../models/common.models';
import {
  DocumentoProveedorApiResponse,
  EnlaceArchivoApiResponse,
  OfertaInsumoApiResponse,
  AceptarInsumoApiRequest,
  ProveedorApiRequest,
  ProveedorApiResponse,
  SolicitudInsumoApiResponse,
  UbicacionProveedorApiRequest,
  ValidacionProveedorApiRequest,
} from '../models/backend.dto';
import {
  aOfertaInsumoResponse,
  aProveedorResponse,
  aSolicitudInsumoResponse,
} from './backend.mappers';
import { Observable, defer, of, throwError } from 'rxjs';
import { delay, map } from 'rxjs/operators';

/**
 * Fachada del portal del proveedor (rol PROVEEDOR). Consume el despacho de
 * insumos: listado de ofertas vigentes y las tres acciones del ciclo de vida.
 *
 * En modo mock delega en MockDbService conservando los mismos contratos y los
 * mismos errores de dominio (409 solicitud tomada, 404 no disponible, 403 no
 * elegible) para que la UI se pruebe end to end sin backend.
 */
@Injectable({
  providedIn: 'root'
})
export class ProveedoresApi {
  private readonly http = inject(HttpClient);
  private readonly apiConfig = inject(ApiConfig);
  private readonly mockDb = inject(MockDbService);

  /**
   * POST /api/proveedores: alta publica y atomica (crea el Usuario rol PROVEEDOR
   * y el perfil en una sola transaccion), igual que POST /api/clientes y
   * POST /api/tecnicos.
   *
   * El request NO lleva `rol`: lo deriva el servidor. Y la respuesta siempre
   * trae `estadoValidacion: 'PENDIENTE'`, porque V8 dejo la columna sin DEFAULT
   * y `Proveedor.crear` la declara explicitamente. Un proveedor recien
   * registrado no puede aceptar insumos hasta que un administrador lo aprueba.
   */
  registrar(req: ProveedorRequest): Observable<ProveedorResponse> {
    if (this.apiConfig.useMocks()) {
      return of(this.mockDb.crearProveedor(req)).pipe(delay(300));
    }
    const body: ProveedorApiRequest = {
      name: req.nombre,
      email: req.correo,
      password: req.password,
      phone: req.telefono,
      businessName: req.razonSocial,
      taxId: req.nit,
      acceptsDataPolicy: req.aceptaHabeasData,
    };
    return this.http
      .post<ProveedorApiResponse>(this.apiConfig.url('/proveedores'), body)
      .pipe(map(aProveedorResponse));
  }

  /** GET /api/proveedores/me: perfil propio (estado de validación y datos comerciales). */
  getMiPerfil(): Observable<ProveedorResponse> {
    if (this.apiConfig.useMocks()) {
      const id = this.mockDb.proveedorEnSesion();
      return of<ProveedorResponse>({
        id, razonSocial: '', nit: '', activo: true, estadoValidacion: 'PENDIENTE',
      }).pipe(delay(200));
    }
    return this.http
      .get<ProveedorApiResponse>(this.apiConfig.url('/proveedores/me'))
      .pipe(map(aProveedorResponse));
  }

  /** PUT /api/proveedores/me/perfil: completa razón social y NIT, que el alta ya no pide. */
  completarMiPerfil(razonSocial: string, nit: string): Observable<ProveedorResponse> {
    if (this.apiConfig.useMocks()) {
      return this.getMiPerfil().pipe(map(p => ({ ...p, razonSocial, nit })));
    }
    return this.http
      .put<ProveedorApiResponse>(this.apiConfig.url('/proveedores/me/perfil'), { razonSocial, nit })
      .pipe(map(aProveedorResponse));
  }

  /**
   * GET /api/proveedores/me/documentos: el backend resuelve el proveedor desde
   * el JWT, asi que esta llamada solo puede devolver el expediente propio.
   */
  getMisDocumentos(): Observable<DocumentoProveedorResponse[]> {
    if (this.apiConfig.useMocks()) {
      return of(this.mockDb.documentosDe(this.mockDb.proveedorEnSesion())).pipe(delay(250));
    }
    return this.http
      .get<DocumentoProveedorApiResponse[]>(this.apiConfig.url('/proveedores/me/documentos'))
      .pipe(map(list => list.map(doc => ({ ...doc, fechaVencimiento: doc.fechaVencimiento ?? undefined }))));
  }

  /**
   * POST /api/proveedores/me/documentos: declara un documento del expediente.
   * Metadata-only (tipo + vencimiento): no hay archivo ni upload, y por eso no
   * se envia nada mas.
   */
  registrarDocumento(tipo: string, fechaVencimiento?: string): Observable<DocumentoProveedorResponse> {
    if (this.apiConfig.useMocks()) {
      const enSesion = this.mockDb.proveedorEnSesion();
      return of(this.mockDb.registrarDocumentoProveedor(enSesion, tipo, fechaVencimiento)).pipe(delay(300));
    }
    return this.http
      .post<DocumentoProveedorApiResponse>(this.apiConfig.url('/proveedores/me/documentos'),
        { type: tipo, expiryDate: fechaVencimiento ?? null })
      .pipe(map(doc => ({ ...doc, fechaVencimiento: doc.fechaVencimiento ?? undefined })));
  }

  /**
   * GET /api/proveedores/me/documentos/{docId}/archivo → enlace temporal (5 min) al archivo de un
   * documento **propio**. 404 si es de otro, no existe o no tiene archivo; el enlace no se guarda.
   */
  getMiArchivoDocumento(documentoId: number | string): Observable<EnlaceArchivoApiResponse> {
    if (this.apiConfig.useMocks()) {
      return throwError(() => new Error('Sin archivos en modo demo'));
    }
    return this.http.get<EnlaceArchivoApiResponse>(
      this.apiConfig.url(`/proveedores/me/documentos/${documentoId}/archivo`));
  }

  /**
   * POST /api/proveedores/me/documentos/{id}/archivo (multipart, parte `archivo`): adjunta o reemplaza
   * el archivo de un documento propio. El Content-Type lo fija el navegador (con su boundary).
   */
  subirArchivoDocumento(documentoId: number | string, archivo: File): Observable<DocumentoProveedorResponse> {
    const id = Number(documentoId);
    if (this.apiConfig.useMocks()) {
      const proveedorId = this.mockDb.proveedorEnSesion();
      const documento = this.mockDb.documentosDe(proveedorId).find(d => d.id === id);
      if (!documento) {
        return throwError(() => new Error('Documento no encontrado'));
      }
      const actualizado = { ...documento, tieneArchivo: true };
      this.mockDb.documentosProveedor.update(todos => ({
        ...todos,
        [proveedorId]: (todos[proveedorId] ?? []).map(d => (d.id === id ? actualizado : d)),
      }));
      return of(actualizado).pipe(delay(300));
    }
    const cuerpo = new FormData();
    cuerpo.append('archivo', archivo);
    return this.http
      .post<DocumentoProveedorApiResponse>(this.apiConfig.url(`/proveedores/me/documentos/${documentoId}/archivo`), cuerpo)
      .pipe(map(doc => ({ ...doc, fechaVencimiento: doc.fechaVencimiento ?? undefined })));
  }

  /** GET /api/proveedores/incumplimientos (admin): los 200 más recientes. */
  getIncumplimientos(): Observable<IncumplimientoInsumo[]> {
    if (this.apiConfig.useMocks()) {
      return of(this.mockDb.incumplimientos()).pipe(delay(200));
    }
    return this.http.get<IncumplimientoInsumo[]>(this.apiConfig.url('/proveedores/incumplimientos'));
  }

  /**
   * PUT /api/proveedores/me/ubicacion: donde opera el proveedor. Sin ubicacion no
   * recibe solicitudes: el aviso se reparte por radio alrededor de la entrega.
   */
  fijarMiUbicacion(latitud: number, longitud: number): Observable<ProveedorResponse> {
    if (this.apiConfig.useMocks()) {
      return this.getMiPerfil().pipe(map(p => ({ ...p, latitud, longitud })));
    }
    const body: UbicacionProveedorApiRequest = { latitude: latitud, longitude: longitud };
    return this.http
      .put<ProveedorApiResponse>(this.apiConfig.url('/proveedores/me/ubicacion'), body)
      .pipe(map(aProveedorResponse));
  }

  /**
   * GET /api/proveedores/{id}/documentos: expediente de un proveedor puntual para
   * que un administrador lo revise antes de aprobar o rechazar su validacion.
   * El mock responde lo que tenga guardado para ese id.
   */
  /**
   * GET /api/proveedores/{id}/documentos/{docId}/archivo → enlace temporal (5 min) al archivo de un
   * documento del proveedor. Lo pide quien valida documentación; el enlace no se guarda.
   */
  getArchivoDocumento(proveedorId: string, documentoId: number | string): Observable<EnlaceArchivoApiResponse> {
    if (this.apiConfig.useMocks()) {
      return throwError(() => new Error('Sin archivos en modo demo'));
    }
    return this.http.get<EnlaceArchivoApiResponse>(
      this.apiConfig.url(`/proveedores/${proveedorId}/documentos/${documentoId}/archivo`));
  }

  getDocumentos(proveedorId: string): Observable<DocumentoProveedorApiResponse[]> {
    if (this.apiConfig.useMocks()) {
      const documentos = this.mockDb.documentosDe(proveedorId)
        .map((d) => ({ ...d, fechaVencimiento: d.fechaVencimiento ?? null }));
      return of(documentos as DocumentoProveedorApiResponse[]).pipe(delay(250));
    }
    return this.http.get<DocumentoProveedorApiResponse[]>(
      this.apiConfig.url(`/proveedores/${proveedorId}/documentos`));
  }

  /**
   * PATCH /api/proveedores/{id}/validacion → aprueba o rechaza el expediente.
   * El backend resuelve el proveedor por el id del path y exige rol ADMINISTRADOR;
   * responde 204, por eso el Observable emite void. `motivo` solo viaja cuando
   * viene informado (el rechazo lo lleva; la aprobacion no).
   */
  validarDocumentacion(proveedorId: string, accion: 'APROBAR' | 'RECHAZAR', motivo?: string): Observable<void> {
    if (this.apiConfig.useMocks()) {
      // El mock no modela el estado de validacion del proveedor: no-op documentado.
      return of(undefined).pipe(delay(300));
    }
    const body: ValidacionProveedorApiRequest = { action: accion };
    if (motivo) {
      body.reason = motivo;
    }
    return this.http.patch<void>(this.apiConfig.url(`/proveedores/${proveedorId}/validacion`), body);
  }

  /** GET /api/proveedores/me/solicitudes → ofertas con su requerimiento embebido. */
  getMisSolicitudes(): Observable<OfertaInsumoResponse[]> {
    if (this.apiConfig.useMocks()) {
      return of(this.mockDb.solicitudesProveedor()).pipe(delay(250));
    }
    return this.http
      .get<OfertaInsumoApiResponse[]>(this.apiConfig.url('/proveedores/me/solicitudes'))
      .pipe(map((list) => list.map(aOfertaInsumoResponse)));
  }

  /**
   * POST /api/insumos/{ofertaId}/aceptar con el ETA al que se compromete el
   * proveedor → requerimiento `ASIGNADO`. Una carrera perdida responde 409, una
   * oferta ajena/no vigente 404/409 y un ETA fuera de rango 400.
   */
  aceptar(ofertaId: string, etaMinutos: number, precio?: number): Observable<SolicitudInsumoResponse> {
    if (this.apiConfig.useMocks()) {
      return defer(() => of(this.mockDb.aceptarInsumo(ofertaId, etaMinutos, precio))).pipe(delay(300));
    }
    const body: AceptarInsumoApiRequest =
      precio === undefined ? { etaMinutes: etaMinutos } : { etaMinutes: etaMinutos, precio };
    return this.http
      .post<SolicitudInsumoApiResponse>(this.apiConfig.url(`/insumos/${ofertaId}/aceptar`), body)
      .pipe(map(aSolicitudInsumoResponse));
  }

  /**
   * POST /api/insumos/{id}/despachar → requerimiento `DESPACHADO`. Solo el
   * proveedor ganador; la entrega exige haber despachado antes.
   */
  despachar(requerimientoId: string): Observable<SolicitudInsumoResponse> {
    if (this.apiConfig.useMocks()) {
      return defer(() => of(this.mockDb.despacharInsumo(requerimientoId))).pipe(delay(300));
    }
    return this.http
      .post<SolicitudInsumoApiResponse>(this.apiConfig.url(`/insumos/${requerimientoId}/despachar`), null)
      .pipe(map(aSolicitudInsumoResponse));
  }

  /** POST /api/insumos/{ofertaId}/rechazar → oferta `RECHAZADO`, sin vincular. */
  rechazar(ofertaId: string): Observable<OfertaInsumoResponse> {
    if (this.apiConfig.useMocks()) {
      return defer(() => of(this.mockDb.rechazarInsumo(ofertaId))).pipe(delay(300));
    }
    return this.http
      .post<OfertaInsumoApiResponse>(this.apiConfig.url(`/insumos/${ofertaId}/rechazar`), null)
      .pipe(map(aOfertaInsumoResponse));
  }

  /**
   * POST /api/insumos/{id}/entregar → requerimiento `ENTREGADO`.
   * Solo el proveedor cuya oferta está `ACEPTADA` puede confirmar la entrega, y
   * solo después de despachar.
   */
  entregar(requerimientoId: string): Observable<SolicitudInsumoResponse> {
    if (this.apiConfig.useMocks()) {
      return defer(() => of(this.mockDb.entregarInsumo(requerimientoId))).pipe(delay(300));
    }
    return this.http
      .post<SolicitudInsumoApiResponse>(this.apiConfig.url(`/insumos/${requerimientoId}/entregar`), null)
      .pipe(map(aSolicitudInsumoResponse));
  }
}
