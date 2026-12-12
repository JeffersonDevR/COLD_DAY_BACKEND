/**
 * Contratos EXACTOS del backend Spring Boot (ColdDayApplication).
 *
 * Estos tipos reflejan los DTOs reales devueltos/aceptados por los controllers.
 * NO deben usarse directamente en las páginas: la traducción hacia los modelos de
 * vista del front vive en `backend.mappers.ts`.
 *
 * Fuente: backend/src/main/java/com/sena/cold_day/core/modules/**\/infrastructure/api.
 */
import {
  ActorOt,
  CategoriaServicio,
  EstadoDisputa,
  EstadoLiquidacion,
  EstadoOperativo,
  EstadoOt,
  EstadoRequerimiento,
  EstadoValidacion,
  EstadoValidacionProveedor,
  MedioPago,
  OfertaEstado,
  OfertaInsumoEstado,
  Point,
  Prioridad,
  Rol,
  TarifaFuente,
  TipoCliente,
} from './common.models';

/* ------------------------------------------------------------------ */
/* usuarios                                                            */
/* ------------------------------------------------------------------ */

export interface UsuarioApiResponse {
  id: number;
  nombre: string;
  correo: string;
  telefono: string | null;
  fotoUrl: string | null;
  rol: Rol;
  fechaRegistro: string; // LocalDateTime (sin zona)
  habeasDataAceptado: boolean;
  activo: boolean;
}

export interface TokenApiResponse {
  token: string;
  expiracion: string;
  rol: Rol;
  /** Conjunto de roles derivado del perfil (TokenResponse.java, slice 4). */
  roles: Rol[];
}

export interface UsuarioApiRequest {
  name: string;
  email: string;
  password: string;
  phone?: string;
  photoUrl?: string;
  role?: Rol; // el backend no lo acepta: asigna CLIENTE
  acceptsDataPolicy: boolean;
}

export interface CredencialesApiRequest {
  email: string;
  password: string;
}

export interface RecuperarContrasenaApiRequest {
  email: string;
}

export interface RestablecerContrasenaApiRequest {
  token: string;
  newPassword: string;
}

/**
 * Body de `POST /api/solicitudes-perfil` (SolicitudPerfilApiRequest.java).
 * El campo viaja en camelCase aunque la columna SQL sea `perfil_deseado`.
 * La identidad del solicitante sale del JWT, nunca del body.
 */
export interface SolicitudPerfilApiRequest {
  desiredProfile: 'CLIENTE' | 'TECNICO';
  motivation: string;
}

/* ------------------------------------------------------------------ */
/* clientes                                                            */
/* ------------------------------------------------------------------ */

export interface DireccionPrincipalApi {
  calle: string;
  ciudad: string;
  barrio: string | null;
  ubicacion: Point | null;
}

export interface ClienteApiResponse {
  id: string;
  usuarioId: number;
  nombre: string;
  correo: string;
  telefono: string | null;
  fotoUrl: string | null;
  tipoCliente: TipoCliente;
  direccion: DireccionPrincipalApi;
  activo: boolean;
  /**
   * Solo viene en POST /api/clientes/perfil: el alta del segundo perfil sube
   * `tokenVersion` y entrega acá el JWT de reemplazo. En cualquier otra lectura
   * la clave está ausente (el backend omite el null).
   */
  token?: string;
}

export interface ClienteApiRequest {
  name: string;
  email: string;
  password: string;
  phone?: string;
  photoUrl?: string;
  /** Opcionales en el alta: la dirección se captura al crear la OT; el tipo nace B2C. */
  clientType?: TipoCliente;
  street?: string;
  city?: string;
  neighborhood?: string;
  location?: Point;
  acceptsDataPolicy: boolean;
}

/**
 * Body of POST /api/clientes/perfil (ClientePerfilApiRequest.java): adquisición
 * del segundo perfil CLIENTE por el usuario autenticado. NO lleva `rol`: el rol
 * sale del tipo de perfil, nunca del cuerpo (M5). `barrio` y `ubicacion` son
 * opcionales. El usuario destino es SIEMPRE el principal, no un id del cuerpo.
 */
export interface ClientePerfilApiRequest {
  clientType: TipoCliente;
  street: string;
  city: string;
  neighborhood?: string;
  location?: Point;
}

export interface UbicacionApiRequest {
  latitude: number;
  longitude: number;
}

/* ------------------------------------------------------------------ */
/* tecnicos                                                            */
/* ------------------------------------------------------------------ */

export interface CertificacionApi {
  nombre: string;
  institucion: string | null;
  fechaObtencion: string | null;
  fechaVencimiento: string | null;
}

export interface TecnicoApiResponse {
  id: string;
  usuarioId: number;
  nombre: string;
  correo: string;
  telefono: string | null;
  numeroIdentificacion: string | null;
  fotoUrl: string | null;
  categoriasServicio: CategoriaServicio[];
  estadoOperativo: EstadoOperativo;
  estadoValidacion: EstadoValidacion;
  motivoRechazoValidacion: string | null;
  certificaciones: CertificacionApi[];
  activo: boolean;
  /**
   * Última posición guardada por el técnico (PUT /api/tecnicos/me/ubicacion).
   * `null` mientras nunca haya reportado una.
   */
  ubicacion: Point | null;
  /** Instante ISO-8601 de `ubicacion`; `null` si nunca reportó. */
  ubicacionActualizadaEn: string | null;
  /**
   * Solo viene en POST /api/tecnicos/perfil: el alta del segundo perfil sube
   * `tokenVersion` y entrega acá el JWT de reemplazo. En cualquier otra lectura
   * la clave está ausente (el backend omite el null).
   */
  token?: string;
}

export interface TecnicoCercanoApiResponse {
  id: string;
  nombre: string;
  telefono: string | null;
  fotoUrl: string | null;
  categoriasServicio: CategoriaServicio[];
  distanciaKm: number;
  latitud: number;
  longitud: number;
  disponible: boolean;
}

export interface TecnicoApiRequest {
  name: string;
  email: string;
  password: string;
  phone?: string;
  /** Opcionales en el alta: cédula y especialidades se piden al entrar a la app. */
  idNumber?: string;
  photoUrl?: string;
  serviceCategories?: CategoriaServicio[];
  certifications?: CertificacionApi[];
  acceptsDataPolicy: boolean;
}

/**
 * Body of POST /api/tecnicos/perfil (TecnicoPerfilApiRequest.java): adquisición
 * del segundo perfil TECNICO por el usuario autenticado. NO lleva `rol`: el rol
 * sale del tipo de perfil, nunca del cuerpo (M5). El usuario destino es SIEMPRE
 * el principal, no un id del cuerpo.
 */
export interface TecnicoPerfilApiRequest {
  idNumber: string;
  serviceCategories: CategoriaServicio[];
  certifications?: CertificacionApi[];
}

export interface ValidacionTecnicoApiRequest {
  /** El backend aprueba SOLO con "APROBAR"; cualquier otro valor rechaza. */
  action: 'APROBAR' | 'RECHAZAR';
  reason?: string;
}

export interface EstadoOperativoApiRequest {
  operationalStatus: EstadoOperativo;
}

export interface DocumentoTecnicoApiRequest {
  type: string;
  /** Fecha de expedición: obligatoria en el backend (@NotNull). */
  issueDate: string;
  expiryDate?: string;
}

export interface DocumentoTecnicoApiResponse {
  id: number;
  /** El backend serializa TecnicoId como {"valor": "<uuid>"}. */
  tecnicoId: { valor: string } | string;
  tipo: string;
  fechaExpedicion: string | null;
  fechaVencimiento: string | null;
  vigente: boolean;
  /** El documento tiene un archivo en el bucket (la clave nunca viaja al cliente). */
  tieneArchivo?: boolean;
}

/* ------------------------------------------------------------------ */
/* proveedores                                                         */
/* ------------------------------------------------------------------ */

export interface ProveedorApiRequest {
  name: string;
  email: string;
  password: string;
  phone?: string;
  businessName?: string;
  taxId?: string;
  acceptsDataPolicy: boolean;
}

/** ProveedorApiResponse.java: expone la identidad comercial y su usuarioId, sin credenciales. */
export interface ProveedorApiResponse {
  id: string;
  usuarioId: number;
  /** `null` hasta que el proveedor completa sus datos comerciales. */
  razonSocial: string | null;
  nit: string | null;
  telefono: string | null;
  activo: boolean;
  creadoEn: string | null;
  /**
   * EstadoValidacionProveedor.java. El backend siempre lo emite, tambien en el
   * alta: un proveedor recien registrado nace `PENDIENTE` porque V8 dejo la
   * columna sin DEFAULT y `Proveedor.crear` la declara de forma explicita.
   */
  estadoValidacion: EstadoValidacionProveedor;
  /** `null` hasta que el proveedor fija donde opera. */
  latitud: number | null;
  longitud: number | null;
}

/** UbicacionProveedorApiRequest.java: donde opera el proveedor. */
export interface UbicacionProveedorApiRequest {
  latitude: number;
  longitude: number;
}

/** AceptarInsumoApiRequest.java: los minutos a los que se compromete el proveedor. */
export interface AceptarInsumoApiRequest {
  etaMinutes: number;
  /** Total que cobra el proveedor por los repuestos (COP). */
  precio?: number;
}

/** DocumentoProveedorApiRequest.java: solo metadata, sin archivo ni upload. */
export interface DocumentoProveedorApiRequest {
  type: string;
  expiryDate?: string | null;
}

/** DocumentoProveedorApiResponse.java: el expediente es metadata-only. */
export interface DocumentoProveedorApiResponse {
  id: number;
  tipo: string;
  fechaVencimiento: string | null;
  /** El documento tiene un archivo en el bucket (la clave nunca viaja al cliente). */
  tieneArchivo?: boolean;
}

/** Enlace de lectura que devuelve el backend: vence solo (5 min) y no se guarda ni se registra. */
export interface EnlaceArchivoApiResponse {
  url: string;
  venceEn: string;
}

/** ValidacionProveedorApiRequest.java: espeja ValidacionTecnicoApiRequest. */
export interface ValidacionProveedorApiRequest {
  /** El backend aprueba SOLO con "APROBAR"; cualquier otro valor rechaza. */
  action: 'APROBAR' | 'RECHAZAR';
  reason?: string;
}

/* ------------------------------------------------------------------ */
/* ot                                                                  */
/* ------------------------------------------------------------------ */

export interface DiagnosticoApi {
  fallaDetectada: string;
  observaciones: string | null;
  registradoEn: string;
}

export interface PresupuestoApi {
  costoManoObra: number;
  costoRepuestos: number;
  emitidoEn: string;
  /** Los repuestos esperan el precio de los proveedores: el cliente aún no puede aprobar. */
  repuestosPendientes?: boolean;
}

export interface OtApiResponse {
  id: string;
  /**
   * Código legible de la OT (`OT-YYYY-####`). Opcional a propósito, como
   * `actaFirmada`: la columna es nullable y una fila anterior al backfill de
   * V14 puede no traerlo. La UI cae a su propio texto, nunca al UUID.
   */
  codigo?: string | null;
  clienteId: string;
  tecnicoId: string | null;
  estado: EstadoOt;
  /**
   * Prioridad real de la orden. El backend la devuelve siempre (V17), pero se
   * declara opcional para no romper los fixtures de test que aún no la traen;
   * el mapper cae a 'MEDIA' con `??`.
   */
  prioridad?: Prioridad | null;
  categoriaServicio: CategoriaServicio;
  descripcionFalla: string;
  direccion: string;
  radioKm: number;
  creadaEn: string;
  canceladaPor: ActorOt | null;
  motivoCancelacion: string | null;
  tarifaVisita: number | null;
  /** WS5: el backend expone si la tarifa de visita ya fue cobrada. */
  visitaPagada: boolean;
  diagnostico: DiagnosticoApi | null;
  presupuesto: PresupuestoApi | null;
  latitud: number | null;
  longitud: number | null;
  clienteNombre: string | null;
  tecnicoNombre: string | null;
  /** Teléfono del técnico asignado; solo en el detalle de la OT. */
  tecnicoTelefono?: string | null;
  /** Solo en el detalle que lee el técnico asignado con la orden en curso. */
  clienteTelefono?: string | null;
  /** Calificación que el cliente dejó sobre esta OT (null si todavía no calificó). */
  calificacionEstrellas?: number | null;
  calificacionComentario?: string | null;
  calificacionEn?: string | null;
  /** OT column `auxiliares_requeridos`: always present, 0 for legacy rows. */
  auxiliaresRequeridos: number;
  /**
   * Acta de garantía firmada (V11). La FIRMA no viaja aquí: puede llegar a
   * ~1 MB y cada lectura de la OT arrastraría la tinta. El backend persiste
   * código e instante juntos, así que `true` sin código no puede ocurrir.
   *
   * Opcionales a propósito: el mapper trata la ausencia igual que `false`, y
   * así un fixture de test o una fila de una versión anterior del backend no
   * obliga a mentir para compilar.
   */
  actaFirmada?: boolean;
  actaCodigoVerificacion?: string | null;
  actaFirmadaEn?: string | null;
  /**
   * Instante (ISO-8601) en que el técnico confirmó su llegada al sitio.
   *
   * Opcional a propósito: la llegada es un HECHO y no una transición, así que
   * no hay estado del que deducirla. Viene `null` mientras nadie la reporta.
   */
  llegadaEn?: string | null;
  /**
   * Historial de estados de la orden (append-only), tal como lo expone el
   * backend en la respuesta de la OT.
   *
   * Opcional a propósito: un listado o la respuesta de una mutación pueden no
   * traerlo, y el mapper no completa lo que el servidor no envió.
   */
  historial?: HistorialEstadoApiResponse[];
}

/**
 * Respuesta real de POST /api/ot/{otId}/acta (ActaGuarantiaApiResponse.java).
 * Es lo único que autoriza a la UI a afirmar que el acta existe.
 */
export interface ActaGarantiaApiResponse {
  otId: string;
  codigoVerificacion: string;
  firmadaEn: string;
}

export interface OtApiRequest {
  serviceCategory: CategoriaServicio;
  faultDescription: string;
  evidenceUrls?: string[];
  address: string;
  latitude: number;
  longitude: number;
}

/** Una línea de insumo libre declarada por el técnico (spec disp.R1, AD5). */
/** Linea de insumo en los REQUESTS (InsumoLineaApiRequest.java). */
export interface InsumoLineaApiRequest {
  description: string;
  quantity: number;
}

/** Linea de insumo en las RESPUESTAS (siguen en espanol). */
export interface InsumoLineaApi {
  descripcion: string;
  cantidad: number;
}

/**
 * Requerimiento de insumos (SolicitudInsumoApiResponse.java): estado raíz del
 * despacho + las líneas declaradas. `estado` ∈ {SOLICITADO, ASIGNADO,
 * DESPACHADO, ENTREGADO, SIN_PROVEEDOR}.
 */
export interface SolicitudInsumoApiResponse {
  id: string;
  otId: string;
  tecnicoId: string;
  estado: EstadoRequerimiento;
  observaciones: string | null;
  items: InsumoLineaApi[];
  creadaEn: string | null;
  expiraEn: string | null;
  resueltaEn: string | null;
  etaMinutos: number | null;
  distanciaKm: number | null;
  aceptadaEn: string | null;
  despachadaEn: string | null;
  radioKm: number | null;
  /** Precio total que cobra el proveedor ganador; null si aún no lo hay. */
  precioTotal?: number | null;
}

/**
 * Oferta de insumos (OfertaInsumoApiResponse.java): estado por proveedor
 * (PENDIENTE, ACEPTADA, RECHAZADO, EXPIRADA, CANCELADA) con el requerimiento
 * embebido cuando el caller lo posee.
 */
export interface OfertaInsumoApiResponse {
  id: string;
  requerimientoId: string;
  proveedorId: string;
  estado: OfertaInsumoEstado;
  creadaEn: string | null;
  expiraEn: string | null;
  resueltaEn: string | null;
  distanciaKm: number | null;
  etaSugeridoMinutos: number | null;
  requerimiento: SolicitudInsumoApiResponse | null;
}

export interface DiagnosticoApiRequest {
  detectedFault: string;
  notes?: string;
  laborCost: number;
  partsCost: number;
  /** Con insumos, los repuestos esperan el precio de los proveedores. */
  presupuestoDiferido?: boolean;
  /**
   * Opcional: cero insumos no crean requerimiento y dejan el diagnóstico
   * intacto. Las líneas viven en las tablas de despacho, nunca en el JSON
   * `diagnostico` (AD5).
   */
  supplies?: InsumoLineaApiRequest[];
}

/**
 * POST /api/ot/{id}/insumos (InsumoSolicitudApiRequest.java): solicitud de
 * repuestos a posteriori del técnico asignado. A diferencia del diagnóstico,
 * las líneas son obligatorias (`@NotEmpty`: una petición vacía es 400, no un
 * no-op) y `observaciones` es opcional (max 1000, el backend la limpia).
 */
export interface InsumoSolicitudApiRequest {
  notes: string | null;
  supplies: InsumoLineaApiRequest[];
}

export interface CancelarOtApiRequest {
  reason: string;
}

export interface RechazoPresupuestoApiRequest {
  reason?: string;
}

export interface HistorialEstadoApiResponse {
  estadoOrigen: EstadoOt | null;
  estadoDestino: EstadoOt;
  actor: ActorOt;
  ocurridoEn: string;
  motivo: string | null;
}

/**
 * Resumen reducido de la OT que viaja embebido en una oferta pendiente.
 *
 * NO es un OtApiResponse completo a propósito: quien sostiene una oferta
 * PENDIENTE todavía no participa de la orden, así que los datos posteriores a
 * la asignación (diagnostico, presupuesto, actaCodigoVerificacion, clienteId,
 * tarifaVisita, calificacion*) quedan fuera y no se agregarán.
 */
export interface OfertaOtResumenApiResponse {
  id: string;
  /**
   * Código legible de la OT ofertada. Es lo que el técnico lee y cita; el `id`
   * sigue viajando porque es el que resuelve las rutas.
   */
  codigo?: string | null;
  estado: EstadoOt;
  categoriaServicio: CategoriaServicio;
  descripcionFalla: string;
  direccion: string;
  clienteNombre: string | null;
  latitud: number;
  longitud: number;
}

export interface OfertaOtApiResponse {
  id: string;
  otId: string;
  tecnicoId: string;
  radioKm: number;
  estado: OfertaEstado;
  creadaEn: string;
  expiraEn: string;
  /**
   * Resumen reducido de la OT embebido por el backend (ver OfertaOtResumenApiResponse).
   *
   * Puede llegar `null`: el backend mantiene una rama defensiva para una oferta
   * cuyo orden no se pudo resolver. El consumidor DEBE descartar esa oferta en
   * vez de leerla, o la lista entera se cae.
   */
  ot: OfertaOtResumenApiResponse | null;
}

/**
 * Oferta con su resumen de OT garantizado. Es lo que el mapper necesita: el
 * filtro de `getOfertasParaTecnico` descarta las ofertas sin orden, así que para
 * cuando el mapper las ve, el resumen ya no puede ser null.
 */
export type OfertaOtConResumen = OfertaOtApiResponse & { ot: OfertaOtResumenApiResponse };

export interface TarifaEstimarApiRequest {
  latitude: number;
  longitude: number;
}

/**
 * Respuesta real de POST /api/ot/tarifa/estimar (TarifaEstimadaResponse.java).
 * `banda` y `tarifa` son `null` explicito cuando `fueraDeRango` es true.
 */
export interface TarifaEstimadaApiResponse {
  distanciaKm: number;
  tarifaFuente: TarifaFuente;
  banda: number | null;
  tarifa: number | null;
  fueraDeRango: boolean;
}

/* ------------------------------------------------------------------ */
/* administracion / liquidaciones / disputas                           */
/* ------------------------------------------------------------------ */

export interface LiquidacionApiResponse {
  id: string;
  otId: string;
  /** Código legible de la OT liquidada; el backend lo expone junto al `otId`. */
  otCodigo?: string | null;
  tecnicoId: string;
  montoCobrado: number;
  medioPago: MedioPago;
  porcentajeComision: number;
  valorComision: number;
  estado: EstadoLiquidacion;
  comprobanteUrl: string | null;
  motivoRechazo: string | null;
  creadaEn: string;
  verificadaEn: string | null;
  tecnicoNombre: string | null;
  /** La consignación tiene foto o PDF del comprobante en el bucket. */
  tieneArchivo?: boolean;
  /** Quién aprobó; `REVOCADA` si se retiró la aprobación. */
  aprobadaPor?: 'SISTEMA' | 'PERSONA' | 'REVOCADA' | null;
}

export interface RegistrarPagoApiRequest {
  amountCharged: number;
  paymentMethod: MedioPago;
}

export interface ComprobanteApiRequest {
  receiptUrl: string;
}

export interface RechazoLiquidacionApiRequest {
  reason: string;
}

export interface DisputaApiResponse {
  id: string;
  otId: string;
  /** Código legible de la OT en disputa; el backend lo expone junto al `otId`. */
  otCodigo?: string | null;
  motivo: string;
  estado: EstadoDisputa;
  resolucion: string | null;
  creadaEn: string;
  resueltaEn: string | null;
  clienteNombre: string | null;
  tecnicoNombre: string | null;
}

export interface AbrirDisputaApiRequest {
  reason: string;
}

export interface ResolverDisputaApiRequest {
  withAgreement: boolean;
  resolution: string;
}

export interface MetricasAdminApiResponse {
  otsEnEjecucion: number;
  otsPorEstado: Partial<Record<EstadoOt, number>>;
  tecnicosVerificados: number;
  tecnicosTotales: number;
  tecnicosBloqueadosPorLiquidacion: number;
  tecnicosDisponibles: number;
  tiempoPromedioAsignacionSegundos: number | null;
  disputasAbiertas: number;
  liquidacionesPendientesVerificacion: number;
  totalRecaudoMesCop: number;
  comisionesMesCop: number;
  distribucionCategorias: { categoria: CategoriaServicio; cantidad: number; porcentaje: number }[];
  historicoSemanal: { dia: string; completadas: number; canceladas: number }[];
}

/* ------------------------------------------------------------------ */
/* maps                                                               */
/* ------------------------------------------------------------------ */

export interface EstadoMapsApiResponse {
  enabled: boolean;
  configured: boolean;
  language: string;
  region: string;
}

export interface DireccionApiResponse {
  direccionFormateada: string;
  latitud: number;
  longitud: number;
  placeId: string;
}

export interface SugerenciaApiResponse {
  descripcion: string;
  placeId: string;
}

/**
 * Route measured by the backend through the Mapbox Directions API.
 * `polyline` is the encoded street geometry; it may be `""` when Mapbox
 * answered without geometry, in which case the map falls back to a straight
 * line.
 */
export interface RutaApi {
  distanciaKm: number;
  duracionMin: number;
  polyline: string;
}
