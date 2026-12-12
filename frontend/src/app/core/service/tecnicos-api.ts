import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { ApiConfig, paginaOt } from './api.config';
import { MockDbService } from './mock-db.service';
import { TokenStorageService } from './token-storage.service';
import {
  TecnicoResponse,
  TecnicoCercano,
  OfertaTecnicoResponse,
  EstadoOperativo,
  OtResponse,
  DiagnosticoRequest,
  DocumentoTecnicoResponse,
  MedioPago,
  TipoDocumentoTecnico,
  CategoriaServicio,
  SolicitudInsumoResponse,
  InsumoSolicitud,
  Point
} from '../models/common.models';
import {
  DocumentoTecnicoApiResponse,
  EnlaceArchivoApiResponse,
  OfertaOtApiResponse,
  OfertaOtConResumen,
  OtApiResponse,
  SolicitudInsumoApiResponse,
  TecnicoApiRequest,
  TecnicoApiResponse,
  TecnicoCercanoApiResponse,
  TecnicoPerfilApiRequest,
  UbicacionApiRequest,
} from '../models/backend.dto';
import {
  aDiagnosticoApiRequest,
  aDocumentoTecnico,
  aInsumoSolicitudApiRequest,
  aOfertaTecnico,
  aOtResponse,
  aSolicitudInsumoResponse,
  aTecnicoCercano,
  aTecnicoResponse,
} from './backend.mappers';
import { Observable, defer, of, throwError } from 'rxjs';
import { delay, map } from 'rxjs/operators';
import { pendienteBackend } from '../errorStatus/pendiente-backend';

/**
 * Technician that owns the mock session (`usuarioId: 6`, juan.tecnico@coldday.com.co).
 * Only used by the mock branch: the real endpoint resolves the technician from
 * the principal, so no id travels in the request.
 */
const MOCK_TECNICO_PROPIO_ID = 'TEC-001';

/**
 * Descarta las ofertas cuyo orden no vino en la respuesta (`ot: null`, rama
 * defensiva del backend). Además le dice a TypeScript que después del filtro el
 * resumen es no-null, así el mapper no necesita comprobarlo de nuevo.
 */
function conOrden(
  oferta: OfertaOtApiResponse,
): oferta is OfertaOtConResumen {
  return oferta.ot !== null;
}

@Injectable({
  providedIn: 'root'
})
export class TecnicosApi {
  private readonly http = inject(HttpClient);
  private readonly apiConfig = inject(ApiConfig);
  private readonly mockDb = inject(MockDbService);
  private readonly tokenStorage = inject(TokenStorageService);

  /**
   * POST /api/tecnicos: endpoint público que crea el Usuario (rol TECNICO) y su
   * perfil de técnico en una sola transacción. No usar junto con /api/usuarios.
   */
  registrar(request: TecnicoApiRequest): Observable<TecnicoApiResponse> {
    return this.http.post<TecnicoApiResponse>(this.apiConfig.url('/tecnicos'), request);
  }

  /**
   * POST /api/tecnicos/perfil: adquisición del SEGUNDO perfil (TECNICO) por un
   * usuario ya autenticado. El backend resuelve el usuario desde el principal,
   * así que no viaja ningún id en la ruta ni en el cuerpo; el rol sale del tipo
   * de perfil, nunca del body (M5). En éxito el backend sube `tokenVersion` y
   * devuelve en `token` el JWT de reemplazo: el llamador lo adopta sin cerrar la
   * sesión. Solo un backend legado sin `token` obliga a reautenticarse.
   */
  crearMiPerfil(request: TecnicoPerfilApiRequest): Observable<TecnicoApiResponse> {
    if (this.apiConfig.useMocks()) {
      const fake: TecnicoApiResponse = {
        id: `TEC-${Date.now()}`,
        usuarioId: 0,
        nombre: 'Perfil técnico (mock)',
        correo: '',
        telefono: null,
        numeroIdentificacion: request.idNumber,
        fotoUrl: null,
        categoriasServicio: request.serviceCategories,
        estadoOperativo: 'DISPONIBLE',
        estadoValidacion: 'PENDIENTE',
        motivoRechazoValidacion: null,
        certificaciones: [],
        activo: true,
        ubicacion: null,
        ubicacionActualizadaEn: null,
        token: this.tokenStorage.createMockJwtConRolAdicional('TECNICO'),
      };
      return of(fake).pipe(delay(300));
    }
    return this.http.post<TecnicoApiResponse>(this.apiConfig.url('/tecnicos/perfil'), request);
  }

  /** GET /api/tecnicos/me/ots → OTs asignadas al técnico autenticado. */
  getMisOts(pagina = 0, tamano = 100): Observable<OtResponse[]> {
    if (this.apiConfig.useMocks()) {
      return of([]).pipe(delay(200));
    }
    return this.http
      .get<OtApiResponse[]>(this.apiConfig.url('/tecnicos/me/ots'), { params: paginaOt(pagina, tamano) })
      .pipe(map(list => list.map(aOtResponse)));
  }

  /** GET /api/tecnicos/me/documentos → documentos del técnico autenticado. */
  getMisDocumentos(): Observable<DocumentoTecnicoResponse[]> {
    if (this.apiConfig.useMocks()) {
      return of([]).pipe(delay(200));
    }
    return this.http
      .get<DocumentoTecnicoApiResponse[]>(this.apiConfig.url('/tecnicos/me/documentos'))
      .pipe(map(list => list.map(aDocumentoTecnico)));
  }

  /** GET /api/tecnicos/{id}/documentos → lo que declaró un técnico, para validarlo. */
  getDocumentos(tecnicoId: string): Observable<DocumentoTecnicoResponse[]> {
    if (this.apiConfig.useMocks()) {
      return of(this.mockDb.tecnicos().find((t) => t.id === tecnicoId)?.documentos ?? []).pipe(delay(200));
    }
    return this.http
      .get<DocumentoTecnicoApiResponse[]>(this.apiConfig.url(`/tecnicos/${tecnicoId}/documentos`))
      .pipe(map((list) => list.map(aDocumentoTecnico)));
  }

  /**
   * GET /api/tecnicos/{id}/documentos/{docId}/archivo → enlace temporal (5 min) al archivo de un
   * documento. Lo pide quien valida documentación; el enlace no se guarda.
   */
  getArchivoDocumento(tecnicoId: string, documentoId: string): Observable<EnlaceArchivoApiResponse> {
    if (this.apiConfig.useMocks()) {
      return throwError(() => new Error('Sin archivos en modo demo'));
    }
    return this.http.get<EnlaceArchivoApiResponse>(
      this.apiConfig.url(`/tecnicos/${tecnicoId}/documentos/${documentoId}/archivo`));
  }

  /**
   * GET /api/tecnicos/cercanos?lat&lng&radioKm&categoria → técnicos disponibles
   * dentro del radio, listos para pintar el radar del cliente.
   */
  getTecnicosCercanos(centro: Point, radioKm: number, categoria?: CategoriaServicio): Observable<TecnicoCercano[]> {
    if (this.apiConfig.useMocks()) {
      return of([]).pipe(delay(200));
    }
    let params = new HttpParams()
      .set('lat', centro.latitud)
      .set('lng', centro.longitud)
      .set('radioKm', radioKm);
    if (categoria) {
      params = params.set('categoria', categoria);
    }
    return this.http
      .get<TecnicoCercanoApiResponse[]>(this.apiConfig.url('/tecnicos/cercanos'), { params })
      .pipe(map((list) => list.map(aTecnicoCercano)));
  }

  /** GET /api/tecnicos → TecnicoApiResponse[] traducido al modelo de vista. */
  getTecnicos(): Observable<TecnicoResponse[]> {
    if (this.apiConfig.useMocks()) {
      return of(this.mockDb.tecnicos()).pipe(delay(250));
    }
    return this.http
      .get<TecnicoApiResponse[]>(this.apiConfig.url('/tecnicos'))
      .pipe(map(list => list.map(aTecnicoResponse)));
  }

  /**
   * GET /api/tecnicos/me → perfil del técnico autenticado. El backend lo
   * resuelve desde el JWT, sin enviar ningún id en la petición.
   */
  getMiPerfil(): Observable<TecnicoResponse> {
    if (this.apiConfig.useMocks()) {
      const tecnico = this.mockDb.tecnicos().find(t => t.id === MOCK_TECNICO_PROPIO_ID);
      if (!tecnico) {
        return throwError(() => new Error('Perfil de técnico no disponible en mocks'));
      }
      return of(tecnico).pipe(delay(150));
    }
    return this.http
      .get<TecnicoApiResponse>(this.apiConfig.url('/tecnicos/me'))
      .pipe(map(aTecnicoResponse));
  }

  /**
   * GET /api/tecnicos/me/ofertas → ofertas del técnico autenticado. El backend
   * embebe un resumen reducido de la OT en cada oferta, así que NO se consulta
   * GET /api/ot/{id} por oferta: quien sostiene una oferta PENDIENTE no es
   * participante de la orden y ese fetch devolvía 403, perdiendo toda la lista.
   * `tecnicoId` no lo usa el backend (sale del JWT).
   */
  getOfertasParaTecnico(tecnicoId: string): Observable<OfertaTecnicoResponse[]> {
    if (this.apiConfig.useMocks()) {
      const ofertas = this.mockDb.ofertas().filter(o => o.tecnicoId === tecnicoId && o.estado === 'PENDIENTE');
      return of(ofertas).pipe(delay(200));
    }
    return this.http
      .get<OfertaOtApiResponse[]>(this.apiConfig.url('/tecnicos/me/ofertas'))
      .pipe(
        // Una oferta sin orden resuelta no se puede renderizar: el backend la
        // emite con `ot: null` en un caso defensivo y se descarta acá para no
        // tumbar la lista completa.
        map(ofertas => ofertas.filter(conOrden).map(aOfertaTecnico)),
      );
  }

  /**
   * POST /api/ofertas/{ofertaId}/aceptar con body OPCIONAL
   * `{ auxiliaresRequeridos?: number }` → OtApiResponse; el backend resuelve el
   * técnico del principal. Sin `auxiliaresRequeridos` se envía el body vacío y
   * el backend lo trata como 0 (spec: Optional Auxiliar Count at Acceptance).
   * Una carrera perdida responde 409 y la maneja el error interceptor.
   */
  aceptarOferta(ofertaId: string, tecnicoId: string, auxiliaresRequeridos?: number): Observable<boolean> {
    if (this.apiConfig.useMocks()) {
      const ok = this.mockDb.aceptarOferta(ofertaId, tecnicoId, auxiliaresRequeridos ?? 0);
      return of(ok).pipe(delay(300));
    }
    return this.http
      .post<OtApiResponse>(this.apiConfig.url(`/ofertas/${ofertaId}/aceptar`), {
        auxiliaresRequeridos: auxiliaresRequeridos ?? 0,
      })
      .pipe(map(() => true));
  }

  /**
   * Placeholder de mutación: el backend NO expone POST /api/ot/{id}/aceptar.
   * Pendiente(backend): la aceptación es exclusiva de POST /api/ofertas/{id}/aceptar.
   */
  aceptarOt(otId: string, tecnicoId: string): Observable<OtResponse> {
    if (this.apiConfig.useMocks()) {
      const actualizada = this.mockDb.aceptarOt(otId, tecnicoId);
      return of(actualizada).pipe(delay(300));
    }
    return pendienteBackend(
      'aceptación directa de OT (POST /api/ot/{id}/aceptar). Usar POST /api/ofertas/{id}/aceptar',
    );
  }

  /**
   * PUT /api/tecnicos/me/estado con {operationalStatus} (el backend lee la clave
   * `operationalStatus`, NO `estado`) → TecnicoApiResponse; la firma expone boolean.
   *
   * No `tecnicoId`: el endpoint es owner-only y resuelve el técnico desde el
   * principal, así que no hay id que enviar (antes era `/{tecnicoId}/estado`).
   */
  cambiarEstadoOperativo(nuevoEstado: EstadoOperativo): Observable<boolean> {
    if (this.apiConfig.useMocks()) {
      const res = this.mockDb.cambiarDisponibilidadTecnico(MOCK_TECNICO_PROPIO_ID, nuevoEstado);
      return of(res).pipe(delay(200));
    }
    return this.http
      .put<TecnicoApiResponse>(this.apiConfig.url('/tecnicos/me/estado'), {
        operationalStatus: nuevoEstado,
      })
      .pipe(map(() => true));
  }

  actualizarEstadoOperativo(nuevoEstado: EstadoOperativo): Observable<boolean> {
    return this.cambiarEstadoOperativo(nuevoEstado);
  }

  /**
   * PUT /api/tecnicos/me/perfil con {categoriasServicio}: el endpoint es
   * owner-only y resuelve el técnico desde el principal, así que no viaja ningún
   * id en la ruta ni en el cuerpo. Devuelve el perfil actualizado ya mapeado al
   * modelo de vista.
   */
  actualizarMisEspecialidades(
    categorias: CategoriaServicio[],
    numeroIdentificacion?: string,
  ): Observable<TecnicoResponse> {
    if (this.apiConfig.useMocks()) {
      const tecnico = this.mockDb.tecnicos().find(t => t.id === MOCK_TECNICO_PROPIO_ID);
      if (!tecnico) {
        return throwError(() => new Error('Perfil de técnico no disponible en mocks'));
      }
      const actualizado: TecnicoResponse = {
        ...tecnico,
        categorias,
        categoriasServicio: categorias,
        ...(numeroIdentificacion ? { numeroIdentificacion, cedula: numeroIdentificacion } : {}),
      };
      this.mockDb.tecnicos.update(list =>
        list.map(t => (t.id === MOCK_TECNICO_PROPIO_ID ? actualizado : t)),
      );
      return of(actualizado).pipe(delay(200));
    }
    return this.http
      .put<TecnicoApiResponse>(this.apiConfig.url('/tecnicos/me/perfil'), {
        serviceCategories: categorias,
        ...(numeroIdentificacion ? { idNumber: numeroIdentificacion } : {}),
      })
      .pipe(map(aTecnicoResponse));
  }

  /** POST /api/ot/{otId}/iniciar-desplazamiento (sin cuerpo). */
  iniciarDesplazamiento(otId: string): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.avanzarEstadoOt(otId, 'EN_CAMINO', 'TECNICO', 'Técnico en ruta al domicilio del cliente');
      return of(undefined).pipe(delay(200));
    }
    return this.http.post<void>(this.apiConfig.url(`/ot/${otId}/iniciar-desplazamiento`), null);
  }

  /**
   * POST /api/ot/{otId}/llegada (sin cuerpo): el backend registra el hecho de la
   * llegada del técnico (`llegadaEn`) de forma idempotente. Es TECNICO-only y
   * resuelve al técnico desde el principal. No cambia `estado`: la OT sigue en
   * EN_CAMINO y avanza a EN_DIAGNOSTICO al registrar el diagnóstico
   * (POST /api/ot/{otId}/diagnostico).
   */
  llegarADomicilio(otId: string): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.avanzarEstadoOt(otId, 'EN_DIAGNOSTICO', 'TECNICO', 'Técnico ha llegado al domicilio y comienza diagnóstico');
      return of(undefined).pipe(delay(200));
    }
    return this.http.post<void>(this.apiConfig.url(`/ot/${otId}/llegada`), null);
  }

  /** POST /api/ot/{otId}/diagnostico con el body normalizado al contrato del backend. */
  registrarDiagnostico(otId: string, diag: DiagnosticoRequest): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.registrarDiagnostico(otId, diag);
      return of(undefined).pipe(delay(300));
    }
    return this.http.post<void>(this.apiConfig.url(`/ot/${otId}/diagnostico`), aDiagnosticoApiRequest(diag));
  }

  /**
   * POST /api/ot/{otId}/presupuesto/repuestos: completa un presupuesto diferido.
   * El backend suma los precios de los proveedores y los repuestos propios; un
   * proveedor sin precio responde 409.
   */
  completarPresupuesto(otId: string, repuestosPropios = 0): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.completarPresupuesto(otId, repuestosPropios);
      return of(undefined).pipe(delay(300));
    }
    return this.http.post<void>(this.apiConfig.url(`/ot/${otId}/presupuesto/repuestos`), { repuestosPropios });
  }

  /**
   * GET /api/ot/{otId}/insumos (roadmap 2.4): requerimientos de repuestos de la
   * OT, newest first. El backend responde 200 con lista vacía cuando la orden
   * no tiene ninguno; el 403 de otro técnico se deja propagar para que la
   * página lo trate como error de carga (nunca en blanco).
   */
  getInsumosOt(otId: string): Observable<SolicitudInsumoResponse[]> {
    if (this.apiConfig.useMocks()) {
      // La fuente en memoria es el portal del proveedor: cada oferta lleva su
      // requerimiento embebido, así que los requerimientos de la OT se leen de
      // ahí (y GET-after-POST funciona sin otra tabla paralela).
      const esDeEstaOt = (r: SolicitudInsumoResponse | null): r is SolicitudInsumoResponse =>
        r !== null && r.otId === otId;
      const requerimientos = this.mockDb
        .solicitudesProveedor()
        .map((o) => o.requerimiento)
        .filter(esDeEstaOt)
        // Newest first, igual que el backend (creadaEn descendente).
        .sort((a, b) => (b.creadaEn ?? '').localeCompare(a.creadaEn ?? ''));
      return of(requerimientos).pipe(delay(250));
    }
    return this.http
      .get<SolicitudInsumoApiResponse[]>(this.apiConfig.url(`/ot/${otId}/insumos`))
      .pipe(map((list) => list.map(aSolicitudInsumoResponse)));
  }

  /**
   * POST /api/insumos/{id}/cambiar-proveedor: quita el pedido al proveedor cuyo
   * ETA venció sin despacho y lo vuelve a difundir. 409 si ya despachó o si
   * todavía no vence.
   */
  cambiarProveedorInsumo(requerimientoId: string): Observable<SolicitudInsumoResponse> {
    if (this.apiConfig.useMocks()) {
      return defer(() => of(this.mockDb.cambiarProveedorInsumo(requerimientoId))).pipe(delay(300));
    }
    return this.http
      .post<SolicitudInsumoApiResponse>(this.apiConfig.url(`/insumos/${requerimientoId}/cambiar-proveedor`), {})
      .pipe(map(aSolicitudInsumoResponse));
  }

  /**
   * POST /api/ot/{otId}/insumos (roadmap 2.4): repuestos pedidos a posteriori
   * por el técnico asignado. El backend exige al menos una línea (400) y solo
   * acepta OT en ASIGNADA / EN_CAMINO / EN_DIAGNOSTICO / EN_REPARACION /
   * DISPUTADA (409 en terminales); 201 devuelve el requerimiento creado
   * (`SOLICITADO` o `SIN_PROVEEDOR` cuando no hay proveedores elegibles).
   */
  solicitarInsumos(otId: string, solicitud: InsumoSolicitud): Observable<SolicitudInsumoResponse> {
    if (this.apiConfig.useMocks()) {
      return defer(() => of(this.mockDb.crearSolicitudInsumos(otId, solicitud))).pipe(delay(300));
    }
    return this.http
      .post<SolicitudInsumoApiResponse>(this.apiConfig.url(`/ot/${otId}/insumos`), aInsumoSolicitudApiRequest(solicitud))
      .pipe(map(aSolicitudInsumoResponse));
  }

  /**
   * POST /api/ot/{otId}/finalizar (sin body; el backend lo ignora).
   * Pendiente(backend): el cobro real (efectivo/transferencia) se registra en
   * POST /api/liquidaciones/ot/{otId} con {montoCobrado, medioPago} (ver
   * LiquidacionApi.registrarPago); `firmaDataUrl` no tiene soporte en el backend.
   */
  finalizarServicio(otId: string, medioPago: MedioPago, firmaDataUrl?: string): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.finalizarOtConPago(otId, medioPago, firmaDataUrl);
      return of(undefined).pipe(delay(300));
    }
    return this.http.post<void>(this.apiConfig.url(`/ot/${otId}/finalizar`), { paymentMethod: medioPago });
  }

  /**
   * POST /api/tecnicos/{tecnicoId}/documentos con {tipo, fechaExpedicion, fechaVencimiento}.
   * `fechaExpedicion` es obligatoria (backend @NotNull); `fechaVencimiento` es opcional.
   * Pendiente(backend): el backend NO acepta `archivoUrl` en DocumentoTecnicoApiRequest,
   * así que la URL del archivo no se persiste.
   */
  subirDocumento(
    tecnicoId: string,
    tipo: TipoDocumentoTecnico,
    archivoUrl: string,
    fechaExpedicion: string,
    fechaVencimiento?: string
  ): Observable<void> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.subirDocumentoTecnico(tecnicoId, tipo, archivoUrl, fechaExpedicion, fechaVencimiento);
      return of(undefined).pipe(delay(300));
    }
    return this.http
      .post<DocumentoTecnicoApiResponse>(this.apiConfig.url(`/tecnicos/${tecnicoId}/documentos`), {
        type: tipo,
        issueDate: fechaExpedicion,
        expiryDate: fechaVencimiento,
      })
      .pipe(map(() => undefined));
  }

  /**
   * POST /api/tecnicos/{id}/documentos: declara un documento y devuelve el creado (con su id),
   * que hace falta para adjuntarle el archivo. `subirDocumento` descarta la respuesta.
   */
  declararDocumento(
    tecnicoId: string,
    tipo: TipoDocumentoTecnico,
    fechaExpedicion: string,
    fechaVencimiento?: string,
  ): Observable<DocumentoTecnicoResponse> {
    if (this.apiConfig.useMocks()) {
      this.mockDb.subirDocumentoTecnico(tecnicoId, tipo, '', fechaExpedicion, fechaVencimiento);
      return of<DocumentoTecnicoResponse>({
        id: `DOC-${Date.now()}`, tipo, nombre: tipo, fechaExpedicion, fechaVencimiento,
        estadoValidacion: 'PENDIENTE', semaforo: 'AMARILLO', tieneArchivo: false,
      }).pipe(delay(300));
    }
    return this.http
      .post<DocumentoTecnicoApiResponse>(this.apiConfig.url(`/tecnicos/${tecnicoId}/documentos`), {
        type: tipo,
        issueDate: fechaExpedicion,
        expiryDate: fechaVencimiento,
      })
      .pipe(map(aDocumentoTecnico));
  }

  /**
   * GET /api/tecnicos/me/documentos/{docId}/archivo → enlace temporal (5 min) al archivo de un documento
   * **propio**. 404 si es de otro, no existe o no tiene archivo; el enlace no se guarda.
   */
  getMiArchivoDocumento(documentoId: string): Observable<EnlaceArchivoApiResponse> {
    if (this.apiConfig.useMocks()) {
      return throwError(() => new Error('Sin archivos en modo demo'));
    }
    return this.http.get<EnlaceArchivoApiResponse>(
      this.apiConfig.url(`/tecnicos/me/documentos/${documentoId}/archivo`));
  }

  /**
   * POST /api/tecnicos/me/documentos/{id}/archivo (multipart, parte `archivo`): adjunta o reemplaza el
   * archivo de un documento propio. El Content-Type lo fija el navegador (con su boundary): no se pone a mano.
   */
  subirArchivoDocumento(documentoId: string, archivo: File): Observable<DocumentoTecnicoResponse> {
    if (this.apiConfig.useMocks()) {
      return of<DocumentoTecnicoResponse>({
        id: documentoId, tipo: 'OTRO', nombre: archivo.name, estadoValidacion: 'PENDIENTE', tieneArchivo: true,
      }).pipe(delay(300));
    }
    const cuerpo = new FormData();
    cuerpo.append('archivo', archivo);
    return this.http
      .post<DocumentoTecnicoApiResponse>(this.apiConfig.url(`/tecnicos/me/documentos/${documentoId}/archivo`), cuerpo)
      .pipe(map(aDocumentoTecnico));
  }

  /**
   * PUT /api/tecnicos/me/ubicacion: el backend resuelve el técnico desde el JWT
   * (no se envía id). Responde 204 sin cuerpo.
   */
  actualizarUbicacion(request: UbicacionApiRequest): Observable<void> {
    if (this.apiConfig.useMocks()) {
      return of(undefined).pipe(delay(200));
    }
    return this.http.put<void>(this.apiConfig.url('/tecnicos/me/ubicacion'), request);
  }
}
