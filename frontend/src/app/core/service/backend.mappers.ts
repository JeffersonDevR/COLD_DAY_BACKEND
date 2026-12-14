/**
 * Traducción entre los DTOs reales del backend y los modelos de vista del front.
 *
 * Regla: las páginas siguen consumiendo los modelos ricos de `common.models.ts`;
 * toda diferencia de forma/campos con el backend se resuelve ACÁ.
 *
 * Donde el backend no expone un dato, se deja un valor seguro y se marca con
 * Pendiente(backend) para no fingir información que no existe.
 */
import {
  ActaGarantia,
  Certificacion,
  DiagnosticoRequest,
  DisputaResponse,
  DocumentoTecnico,
  HistorialOtItem,
  InsumoSolicitud,
  LiquidacionResponse,
  MetricasAdminResponse,
  OfertaInsumoResponse,
  OfertaTecnicoResponse,
  OtRequest,
  OtResponse,
  ProveedorResponse,
  SolicitudInsumoResponse,
  TarifaEstimadaResponse,
  TecnicoCercano,
  TecnicoResponse,
  TipoDocumentoTecnico,
  UsuarioResponse,
} from '../models/common.models';
import {
  ActaGarantiaApiResponse,
  CertificacionApi,
  DiagnosticoApi,
  DiagnosticoApiRequest,
  DisputaApiResponse,
  DocumentoTecnicoApiResponse,
  HistorialEstadoApiResponse,
  InsumoSolicitudApiRequest,
  LiquidacionApiResponse,
  MetricasAdminApiResponse,
  OfertaInsumoApiResponse,
  OfertaOtConResumen,
  OtApiRequest,
  OtApiResponse,
  PresupuestoApi,
  ProveedorApiResponse,
  SolicitudInsumoApiResponse,
  TarifaEstimadaApiResponse,
  TecnicoApiResponse,
  TecnicoCercanoApiResponse,
  UsuarioApiResponse,
} from '../models/backend.dto';

/** Segundos restantes hasta una fecha ISO; 0 si ya venció o es inválida. */
function segundosHasta(iso: string | null | undefined): number {
  if (!iso) return 0;
  const ms = new Date(iso).getTime() - Date.now();
  return ms > 0 ? Math.floor(ms / 1000) : 0;
}

export function aUsuarioResponse(dto: UsuarioApiResponse): UsuarioResponse {
  return {
    id: dto.id,
    nombre: dto.nombre,
    correo: dto.correo,
    telefono: dto.telefono ?? undefined,
    fotoUrl: dto.fotoUrl ?? undefined,
    rol: dto.rol,
    fechaRegistro: dto.fechaRegistro,
    habeasDataAceptado: dto.habeasDataAceptado,
    activo: dto.activo,
  };
}

export function aCertificacion(dto: CertificacionApi): Certificacion {
  return {
    nombre: dto.nombre,
    institucion: dto.institucion ?? undefined,
    fechaObtencion: dto.fechaObtencion ?? undefined,
    fechaVencimiento: dto.fechaVencimiento ?? undefined,
  };
}

export function aTecnicoResponse(dto: TecnicoApiResponse): TecnicoResponse {
  return {
    id: dto.id,
    usuarioId: dto.usuarioId,
    nombre: dto.nombre,
    nombreCompleto: dto.nombre,
    numeroIdentificacion: dto.numeroIdentificacion ?? undefined,
    cedula: dto.numeroIdentificacion ?? undefined,
    correo: dto.correo,
    telefono: dto.telefono ?? undefined,
    fotoUrl: dto.fotoUrl ?? undefined,
    categorias: dto.categoriasServicio,
    categoriasServicio: dto.categoriasServicio,
    estadoOperativo: dto.estadoOperativo,
    estadoValidacion: dto.estadoValidacion,
    motivoRechazoValidacion: dto.motivoRechazoValidacion ?? undefined,
    certificaciones: (dto.certificaciones ?? []).map(aCertificacion),
    activo: dto.activo,
    // `null` en la wire significa "nunca reportó": se modela como ausencia.
    ubicacionActual: dto.ubicacion ?? undefined,
    ubicacionActualizadaEn: dto.ubicacionActualizadaEn ?? undefined,
    // Pendiente(backend): el backend aún no expone deuda ni documentos en TecnicoApiResponse.
    deudaLiquidacion: 0,
    deudaComisionCop: 0,
    documentos: [],
  };
}

export function aTecnicoCercano(dto: TecnicoCercanoApiResponse): TecnicoCercano {
  return {
    id: dto.id,
    nombre: dto.nombre,
    especialidad: dto.categoriasServicio.map((categoria) => categoria.replace('_', ' ')).join(' · '),
    distanciaKm: dto.distanciaKm,
    lat: dto.latitud,
    lng: dto.longitud,
    disponible: dto.disponible,
    telefono: dto.telefono ?? undefined,
    fotoUrl: dto.fotoUrl ?? undefined,
  };
}

export function aDocumentoTecnico(dto: DocumentoTecnicoApiResponse): DocumentoTecnico {
  return {
    id: String(dto.id),
    tipo: dto.tipo as TipoDocumentoTecnico,
    nombre: dto.tipo,
    fechaExpedicion: dto.fechaExpedicion ?? undefined,
    fechaVencimiento: dto.fechaVencimiento ?? undefined,
    // Pendiente(backend): DocumentoTecnicoApiResponse solo expone `vigente`,
    // no una validación por documento; se aproxima con el semáforo.
    estadoValidacion: dto.vigente ? 'APROBADO' : 'RECHAZADO',
    semaforo: dto.vigente ? 'VERDE' : 'ROJO',
    tieneArchivo: dto.tieneArchivo ?? false,
  };
}

function aPresupuesto(dto: PresupuestoApi): OtResponse['presupuesto'] {
  const total = (dto.costoManoObra ?? 0) + (dto.costoRepuestos ?? 0);
  return {
    aprobado: false,
    total,
    manoObra: dto.costoManoObra ?? 0,
    manoDeObra: dto.costoManoObra ?? 0,
    repuestos: dto.costoRepuestos ?? 0,
    repuestosPendientes: dto.repuestosPendientes === true,
  };
}

function aDiagnostico(dto: DiagnosticoApi): DiagnosticoRequest {
  return {
    fallaDetectada: dto.fallaDetectada,
    diagnostico: dto.fallaDetectada,
    observaciones: dto.observaciones ?? undefined,
  };
}

export function aOtResponse(dto: OtApiResponse): OtResponse {
  return {
    id: dto.id,
    // El código humano viaja tal cual lo emitió el servidor; si la fila es
    // anterior al backfill, queda undefined y la plantilla muestra su fallback.
    codigo: dto.codigo ?? undefined,
    clienteId: dto.clienteId,
    tecnicoId: dto.tecnicoId,
    categoriaServicio: dto.categoriaServicio,
    descripcionFalla: dto.descripcionFalla,
    direccion: dto.direccion,
    estado: dto.estado,
    // El backend siempre envía prioridad (V17); el fallback cubre fixtures y
    // respuestas de versiones anteriores del contrato.
    prioridad: dto.prioridad ?? 'MEDIA',
    diagnostico: dto.diagnostico ? aDiagnostico(dto.diagnostico) : undefined,
    presupuesto: dto.presupuesto ? aPresupuesto(dto.presupuesto) : undefined,
    fechaCreacion: dto.creadaEn,
    // Pendiente(backend): OtApiResponse no expone fecha de actualización.
    fechaActualizacion: dto.creadaEn,
    radioBusquedaKm: dto.radioKm,
    punto: dto.latitud !== null && dto.longitud !== null
      ? { latitud: dto.latitud, longitud: dto.longitud }
      : undefined,
    clienteNombre: dto.clienteNombre ?? undefined,
    tecnicoNombre: dto.tecnicoNombre ?? undefined,
    // Teléfono del técnico asignado: lo usa el botón "Llamar" del seguimiento.
    tecnicoTelefono: dto.tecnicoTelefono ?? undefined,
    clienteTelefono: dto.clienteTelefono ?? undefined,
    // Calificación real de la OT (antes se descartaba y "Ya calificaste" nunca
    // aparecía ni se podía saber si la orden ya tenía reseña).
    calificacion: dto.calificacionEstrellas != null
      ? {
          estrellas: dto.calificacionEstrellas,
          comentario: dto.calificacionComentario ?? undefined,
          fecha: dto.calificacionEn ?? undefined,
        }
      : undefined,
    auxiliaresRequeridos: dto.auxiliaresRequeridos,
    visitaPagada: dto.visitaPagada,
    // La tarifa de visita ya viene registrada en la OT: se expone tal cual
    // para que A7/A8 muestren el valor real (antes se botaba y el desglose
    // del cliente decía "Por confirmar" para siempre).
    tarifaVisita: dto.tarifaVisita ?? undefined,
    evidenciaUrls: [],
    // Acta firmada (V11). El código se muestra tal cual lo emitió el
    // servidor; acá no se deriva ni se recalcula nada.
    actaFirmada: dto.actaFirmada ?? false,
    actaCodigoVerificacion: dto.actaCodigoVerificacion ?? undefined,
    actaFirmadaEn: dto.actaFirmadaEn ?? undefined,
    // La llegada es un hecho, no una transición: el instante viaja tal cual lo
    // emitió el servidor y no se deriva de ningún estado.
    llegadaEn: dto.llegadaEn ?? undefined,
    // El historial de estados viaja en la respuesta de la orden: se traduce
    // tal cual lo emitió el servidor, sin derivar entradas ni inventar
    // momentos. Cuando no viene (un listado, una mutación) queda vacío.
    historial: dto.historial?.map(aHistorialOtItem),
    // Pendiente(backend): barrio requiere un campo que el backend aún no expone.
  };
}

/**
 * Acta de garantía firmada tal como la emitió el servidor. No hay traducción
 * posible ni necesaria: el código es un valor opaco, y cualquier
 * "normalización" en el cliente sería exactamente la fabricación que esta
 * pantalla ya dejó de hacer.
 */
export function aActaGarantia(dto: ActaGarantiaApiResponse): ActaGarantia {
  return {
    otId: dto.otId,
    codigoVerificacion: dto.codigoVerificacion,
    firmadaEn: dto.firmadaEn,
  };
}

/**
 * Normaliza el formulario de creación de OT al contrato del backend.
 * Pendiente(backend): OtApiRequest no acepta `barrio`, `equipoMarca` ni `equipoModelo`;
 * esos campos del formulario no se persisten hoy.
 */
export function aOtApiRequest(req: OtRequest): OtApiRequest {
  return {
    serviceCategory: req.categoriaServicio,
    faultDescription: req.descripcionFalla,
    evidenceUrls: req.evidenciaUrls,
    address: req.direccion,
    latitude: req.latitud,
    longitude: req.longitud,
  };
}

/**
 * El formulario del front usa nombres mixtos (`diagnostico`, `manoDeObra`,
 * `repuestos`) y el backend exige `fallaDetectada`, `costoManoObra`,
 * `costoRepuestos`. Acá se normaliza.
 */
export function aDiagnosticoApiRequest(diag: DiagnosticoRequest): DiagnosticoApiRequest {
  return {
    detectedFault: diag.fallaDetectada ?? diag.diagnostico ?? '',
    notes: diag.observaciones,
    laborCost: diag.costoManoObra ?? diag.manoDeObra ?? 0,
    partsCost: diag.costoRepuestos ?? diag.repuestos ?? 0,
    // AD12: los insumos reemplazan al vestigial `repuestosSugeridos` y viajan
    // al contrato real del backend (POST /api/ot/{id}/diagnostico).
    supplies: (diag.insumos ?? []).map((linea) => ({
      description: linea.descripcion,
      quantity: linea.cantidad,
    })),
    ...(diag.presupuestoDiferido ? { presupuestoDiferido: true } : {}),
  };
}

/**
 * POST /api/ot/{id}/insumos: normaliza la solicitud de repuestos a posteriori.
 * Sin líneas el backend responde 400 (`@NotEmpty`), así que el gate de "no hay
 * líneas" queda en la página; acá solo se recortan textos y `observaciones`
 * viaja como `null` cuando el técnico no escribió nada (opcional en el wire).
 */
export function aInsumoSolicitudApiRequest(solicitud: InsumoSolicitud): InsumoSolicitudApiRequest {
  const observaciones = solicitud.observaciones?.trim();
  return {
    notes: observaciones ?? null,
    supplies: solicitud.insumos.map((linea) => ({
      description: linea.descripcion.trim(),
      quantity: linea.cantidad,
    })),
  };
}

export function aHistorialOtItem(dto: HistorialEstadoApiResponse): HistorialOtItem {  return {
    estado: dto.estadoDestino,
    actor: dto.actor,
    fecha: dto.ocurridoEn,
    motivo: dto.motivo ?? undefined,
    comentario: dto.motivo ?? undefined,
  };
}

export function aOfertaTecnico(dto: OfertaOtConResumen): OfertaTecnicoResponse {
  return {
    id: dto.id,
    otId: dto.otId,
    // La oferta embebe un resumen reducido de la OT: NO hay un GET /api/ot/{id}
    // aparte (quien sostiene una oferta PENDIENTE no es participante de la orden
    // y ese fetch devolvía 403, tumbando toda la lista). El OtResponse se arma
    // con lo que el resumen sí expone.
    ot: {
      id: dto.ot.id,
      codigo: dto.ot.codigo ?? undefined,
      categoriaServicio: dto.ot.categoriaServicio,
      descripcionFalla: dto.ot.descripcionFalla,
      direccion: dto.ot.direccion,
      estado: dto.ot.estado,
      clienteNombre: dto.ot.clienteNombre ?? undefined,
      punto: { latitud: dto.ot.latitud, longitud: dto.ot.longitud },
      // El resumen no expone `auxiliaresRequeridos`: el conteo real lo declara el
      // técnico al aceptar, así que acá se parte de 0.
      auxiliaresRequeridos: 0,
      // `barrio` tampoco viaja en el resumen; queda undefined y la plantilla ya
      // cae a 'Cúcuta' ({{ ot.barrio || 'Cúcuta' }}).
    },
    tecnicoId: dto.tecnicoId,
    // Pendiente(backend): OfertaOtApiResponse no expone distancia; se usa el radio difundido.
    distanciaKm: 0,
    radioVigenteKm: dto.radioKm,
    segundosRestantes: segundosHasta(dto.expiraEn),
    estado: dto.estado,
    fechaCreacion: dto.creadaEn,
  };
}

export function aTarifaEstimadaResponse(dto: TarifaEstimadaApiResponse): TarifaEstimadaResponse {
  return {
    distanciaKm: dto.distanciaKm,
    tarifaFuente: dto.tarifaFuente,
    banda: dto.banda,
    tarifa: dto.tarifa,
    fueraDeRango: dto.fueraDeRango,
  };
}

export function aProveedorResponse(dto: ProveedorApiResponse): ProveedorResponse {
  return {
    id: dto.id,
    usuarioId: dto.usuarioId,
    razonSocial: dto.razonSocial ?? '',
    nit: dto.nit ?? '',
    telefono: dto.telefono ?? undefined,
    activo: dto.activo,
    creadoEn: dto.creadoEn ?? undefined,
    estadoValidacion: dto.estadoValidacion,
    latitud: dto.latitud ?? undefined,
    longitud: dto.longitud ?? undefined,
  };
}

export function aSolicitudInsumoResponse(dto: SolicitudInsumoApiResponse): SolicitudInsumoResponse {
  return {
    id: dto.id,
    otId: dto.otId,
    tecnicoId: dto.tecnicoId,
    estado: dto.estado,
    observaciones: dto.observaciones ?? undefined,
    items: (dto.items ?? []).map((linea) => ({
      descripcion: linea.descripcion,
      cantidad: linea.cantidad,
    })),
    creadaEn: dto.creadaEn ?? undefined,
    expiraEn: dto.expiraEn ?? undefined,
    resueltaEn: dto.resueltaEn ?? undefined,
    etaMinutos: dto.etaMinutos ?? undefined,
    distanciaKm: dto.distanciaKm ?? undefined,
    aceptadaEn: dto.aceptadaEn ?? undefined,
    despachadaEn: dto.despachadaEn ?? undefined,
    radioKm: dto.radioKm ?? undefined,
    precioTotal: dto.precioTotal ?? undefined,
  };
}

export function aOfertaInsumoResponse(dto: OfertaInsumoApiResponse): OfertaInsumoResponse {
  return {
    id: dto.id,
    requerimientoId: dto.requerimientoId,
    proveedorId: dto.proveedorId,
    estado: dto.estado,
    creadaEn: dto.creadaEn ?? undefined,
    expiraEn: dto.expiraEn ?? undefined,
    resueltaEn: dto.resueltaEn ?? undefined,
    distanciaKm: dto.distanciaKm ?? undefined,
    etaSugeridoMinutos: dto.etaSugeridoMinutos ?? undefined,
    // El rechazo responde la oferta sin requerimiento embebido.
    requerimiento: dto.requerimiento ? aSolicitudInsumoResponse(dto.requerimiento) : null,
  };
}

export function aLiquidacionResponse(dto: LiquidacionApiResponse): LiquidacionResponse {
  return {
    id: dto.id,
    otId: dto.otId,
    otCodigo: dto.otCodigo ?? undefined,
    tecnicoId: dto.tecnicoId,
    montoServicio: dto.montoCobrado,
    comision: dto.valorComision,
    estado: dto.estado,
    medioPago: dto.medioPago,
    comprobanteUrl: dto.comprobanteUrl ?? undefined,
    motivoRechazo: dto.motivoRechazo ?? undefined,
    fechaRegistro: dto.creadaEn,
    fechaCreacion: dto.creadaEn,
    fechaVerificacion: dto.verificadaEn ?? undefined,
    tecnicoNombre: dto.tecnicoNombre ?? undefined,
    tieneArchivo: dto.tieneArchivo ?? false,
    aprobadaPor: dto.aprobadaPor ?? undefined,
    // Pendiente(backend): LiquidacionApiResponse no expone referencias de pago.
  };
}

export function aDisputaResponse(dto: DisputaApiResponse): DisputaResponse {
  return {
    id: dto.id,
    otId: dto.otId,
    otCodigo: dto.otCodigo ?? undefined,
    motivo: dto.motivo,
    estado: dto.estado,
    resolucion: dto.resolucion ?? undefined,
    fechaApertura: dto.creadaEn,
    fechaResolucion: dto.resueltaEn ?? undefined,
    clienteNombre: dto.clienteNombre ?? undefined,
    tecnicoNombre: dto.tecnicoNombre ?? undefined,
    // Pendiente(backend): DisputaApiResponse no expone el responsable de la resolución.
  };
}

export function aMetricasAdmin(dto: MetricasAdminApiResponse): MetricasAdminResponse {
  return {
    serviciosEnEjecucion: dto.otsEnEjecucion,
    tecnicosVerificados: dto.tecnicosVerificados,
    tecnicosDisponibles: dto.tecnicosDisponibles,
    tiempoPromedioRespuestaMin:
      dto.tiempoPromedioAsignacionSegundos === null
        ? 0
        : Math.round((dto.tiempoPromedioAsignacionSegundos / 60) * 10) / 10,
    incidenciasActivas: dto.disputasAbiertas,
    totalRecaudoMesCop: dto.totalRecaudoMesCop,
    comisionesMesCop: dto.comisionesMesCop,
    distribucionCategorias: dto.distribucionCategorias,
    historicoSemanal: dto.historicoSemanal,
  };
}
