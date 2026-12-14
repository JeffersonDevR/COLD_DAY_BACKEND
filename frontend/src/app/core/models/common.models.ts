/** Roles soportados por el backend (Rol.java). */
export type Rol = 'CLIENTE' | 'TECNICO' | 'ADMINISTRADOR' | 'CONTABLE' | 'PROVEEDOR' | 'RECURSOS_HUMANOS';

export type CategoriaServicio =
  | 'CAMARAS_VIGILANCIA'
  | 'REFRIGERACION'
  | 'AIRE_ACONDICIONADO'
  | 'LAVADORAS'
  | 'ELECTRICIDAD';

/** Tipo de cliente del backend (TipoCliente.java). */
export type TipoCliente = 'B2B' | 'B2C';

export type EstadoValidacion = 'PENDIENTE' | 'EN_REVISION' | 'APROBADO' | 'RECHAZADO' | 'SUSPENDIDO';

/** Estados operativos del backend (EstadoOperativo.java). */
export type EstadoOperativo =
  | 'DISPONIBLE'
  | 'OCUPADO'
  | 'FUERA_DE_SERVICIO'
  | 'BLOQUEADO_POR_LIQUIDACION';

export type EstadoOt =
  | 'SOLICITADA'
  | 'BUSCANDO_TECNICO'
  | 'ASIGNADA'
  | 'EN_CAMINO'
  | 'EN_DIAGNOSTICO'
  | 'EN_REPARACION'
  | 'FINALIZADA'
  | 'CANCELADA'
  | 'SIN_TECNICOS_DISPONIBLES'
  | 'DISPUTADA';

/** Prioridad real de la orden (Prioridad.java). */
export type Prioridad = 'ALTA' | 'MEDIA' | 'BAJA';

export type OfertaEstado = 'PENDIENTE' | 'ACEPTADA' | 'EXPIRADA' | 'CANCELADA';

export type MedioPago = 'EFECTIVO' | 'TRANSFERENCIA';

/** Estados de liquidación del backend (EstadoLiquidacion.java). */
export type EstadoLiquidacion =
  | 'PENDIENTE_CONSIGNACION'
  | 'EN_VERIFICACION'
  | 'APROBADA'
  | 'RECHAZADA';

/** Estados de disputa del backend (EstadoDisputa.java). */
export type EstadoDisputa = 'ABIERTA' | 'RESUELTA_CON_ACUERDO' | 'RESUELTA_SIN_ACUERDO';

export type ActorOt = 'CLIENTE' | 'TECNICO' | 'ADMINISTRADOR' | 'SISTEMA';

export interface Certificacion {
  id?: string;
  nombre: string;
  institucion?: string;
  numeroRegistro?: string;
  fechaObtencion?: string;
  fechaVencimiento?: string;
  documentoUrl?: string;
  estadoVigencia?: 'VIGENTE' | 'POR_VENCER' | 'VENCIDO';
}

/**
 * Tipos de documento conocidos. El backend serializa `tipo` como string libre,
 * por eso se mantiene abierto a nuevos valores vía el cast en `backend.mappers`.
 */
export type TipoDocumentoTecnico =
  | 'CEDULA'
  | 'ANTECEDENTES'
  | 'ANTECEDENTES_POLICIA'
  | 'CERTIFICACION_CONTE'
  | 'CERTIFICACION_SENA'
  | 'MATRICULA_CONTE'
  | 'RUT'
  | 'OTRO';
export type DocumentoTecnicoResponse = DocumentoTecnico;

export interface DocumentoTecnico {
  id: string;
  tipo: TipoDocumentoTecnico;
  nombre: string;
  archivoUrl?: string;
  fechaExpedicion?: string;
  fechaVencimiento?: string;
  estadoValidacion: EstadoValidacion;
  observaciones?: string;
  semaforo?: 'VERDE' | 'AMARILLO' | 'ROJO';
  /** Tiene archivo en el bucket; se abre con un enlace temporal. */
  tieneArchivo?: boolean;
}

export interface Point {
  latitud: number;
  longitud: number;
}

/** Fuente de la distancia usada en la tarifa de visita (TarifaFuente.java). */
export type TarifaFuente = 'ROAD' | 'LINEAL';

/**
 * Estimacion de tarifa de visita (POST /api/ot/tarifa/estimar). Es solo lectura:
 * no crea ni modifica una OT. Fuera de rango devuelve `banda` y `tarifa` en
 * `null` explicito, nunca un centinela.
 */
export interface TarifaEstimadaResponse {
  distanciaKm: number;
  tarifaFuente: TarifaFuente;
  banda: number | null;
  tarifa: number | null;
  fueraDeRango: boolean;
}

/**
 * Error canónico del backend (ApiError.java): {status, message, fieldErrors}.
 * Los handlers de seguridad y el de Maps devuelven un ARRAY con un solo ApiError.
 */
export interface ApiError {
  status: number;
  message: string;
  fieldErrors?: string[];
}

export interface UsuarioRequest {
  nombre: string;
  correo: string;
  password: string;
  telefono?: string;
  fotoUrl?: string;
  rol: Rol;
  aceptaHabeasData: boolean;
}

export interface UsuarioResponse {
  id: number;
  nombre: string;
  correo: string;
  telefono?: string;
  fotoUrl?: string;
  rol: Rol;
  /**
   * Conjunto de roles derivado del perfil (claim `roles` del JWT). Un usuario
   * dual (Cliente + Técnico) lo trae con ambos; `rol` sigue siendo el primario.
   */
  roles?: Rol[];
  fechaRegistro?: string;
  habeasDataAceptado: boolean;
  activo: boolean;
  token?: string;
}

/**
 * Respuesta real de POST /api/usuarios/login (TokenResponse.java del backend).
 * El backend NO devuelve el perfil del usuario; solo el token, su expiración y el rol.
 * El perfil se reconstruye a partir de los claims del JWT (sub = usuarioId, rol).
 */
export interface TokenResponse {
  token: string;
  /** Refresh token opaco (solo en login y renovación; el JWT reemitido tras adquirir un perfil no lo trae). */
  refreshToken?: string;
  expiracion: string;
  rol: Rol;
  /**
   * Conjunto de roles derivado del perfil (TokenResponse.roles del backend,
   * slice 4). Ausente en tokens legados: en ese caso se cae a `[rol]`.
   */
  roles?: Rol[];
  /**
   * Solo lo rellena el MOCK local. El backend real NO devuelve el perfil en el
   * login; en ese caso se reconstruye desde los claims del JWT (sub = usuarioId, rol).
   */
  usuario?: UsuarioResponse;
}

export interface TecnicoRequest {
  nombre: string;
  correo: string;
  password: string;
  telefono?: string;
  numeroIdentificacion: string;
  fotoUrl?: string;
  categoriasServicio: CategoriaServicio[];
  certificaciones?: Certificacion[];
  aceptaHabeasData: boolean;
}

export interface TecnicoResponse {
  id: string;
  usuarioId?: number;
  nombre: string;
  nombreCompleto?: string;
  cedula?: string;
  correo: string;
  telefono?: string;
  numeroIdentificacion?: string;
  fotoUrl?: string;
  categorias?: CategoriaServicio[];
  categoriasServicio?: CategoriaServicio[];
  estadoOperativo?: EstadoOperativo;
  estadoValidacion?: EstadoValidacion;
  motivoRechazoValidacion?: string;
  certificaciones?: Certificacion[];
  documentos?: DocumentoTecnico[];
  activo?: boolean;
  reputacion?: number; // 1 a 5
  totalServicios?: number;
  serviciosCompletados?: number;
  deudaLiquidacion?: number; // en COP
  deudaComisionCop?: number;
  ubicacionActual?: Point;
  /** Instante ISO-8601 de la última posición reportada (nullable en el backend). */
  ubicacionActualizadaEn?: string;
}

/** Técnico disponible dentro de un radio (radar del cliente). */
export interface TecnicoCercano {
  id: string;
  nombre: string;
  especialidad: string;
  distanciaKm: number;
  lat: number;
  lng: number;
  disponible: boolean;
  telefono?: string;
  fotoUrl?: string;
}

/**
 * Alta de proveedor por el administrador (POST /api/proveedores). El rol
 * PROVEEDOR se aplica en la creación y el admin aporta la contraseña inicial;
 * la contraseña nunca viaja de vuelta en ninguna respuesta.
 */
export interface ProveedorRequest {
  nombre: string;
  correo: string;
  password: string;
  telefono?: string;
  /** Opcionales en el alta: se completan desde el expediente del proveedor. */
  razonSocial?: string;
  nit?: string;
  aceptaHabeasData: boolean;
}

/**
 * Ciclo de validacion documental del proveedor (EstadoValidacionProveedor.java).
 * `PENDIENTE` es el estado de nacimiento de todo proveedor, tenga o no
 * self-registration: V8 dejo `proveedor.estado_validacion` sin DEFAULT, asi que
 * el alta siempre lo declara explicitamente.
 */
export type EstadoValidacionProveedor = 'PENDIENTE' | 'APROBADO' | 'RECHAZADO';

/** Tipo de documento declarado por el proveedor (solo metadata, sin archivo). */
/**
 * Tipos de documento de una empresa. `CEDULA` y `CERTIFICADO` son los heredados:
 * ya no se ofrecen al declarar, pero pueden venir de filas viejas.
 * El backend guarda el tipo como texto libre.
 */
export type TipoDocumentoProveedor =
  | 'RUT'
  | 'CAMARA_COMERCIO'
  | 'CEDULA_REPRESENTANTE'
  | 'CERTIFICACION_BANCARIA'
  | 'CEDULA'
  | 'CERTIFICADO'
  | 'OTRO';

/** Documento del expediente: el backend es metadata-only, no hay upload. */
export interface DocumentoProveedorResponse {
  id: number;
  tipo: string;
  fechaVencimiento?: string;
  /** Tiene archivo en el bucket; se abre con un enlace temporal. */
  tieneArchivo?: boolean;
}

export interface ProveedorResponse {
  id: string;
  usuarioId?: number;
  razonSocial: string;
  nit: string;
  telefono?: string;
  activo: boolean;
  creadoEn?: string;
  /**
   * Estado de la validacion documental. Un proveedor recien registrado llega
   * aqui como `PENDIENTE` y no puede tomar pedidos de insumos hasta que un
   * administrador lo aprueba (`exigirValidado()`).
   */
  estadoValidacion?: EstadoValidacionProveedor;
  /**
   * Donde opera el proveedor. Sin ubicacion no recibe solicitudes de repuestos:
   * el aviso se reparte por radio alrededor del lugar de la entrega.
   */
  latitud?: number;
  longitud?: number;
}

/**
 * Línea de insumo declarada por el técnico en el diagnóstico (spec disp.R1):
 * descripción libre + cantidad positiva. No hay catálogo gestionado (AD5) y
 * reemplaza al vestigial `repuestosSugeridos`, que no tenía contraparte en el
 * backend (AD12).
 */
export interface InsumoLinea {
  descripcion: string;
  cantidad: number;
}

/**
 * Solicitud de repuestos a posteriori (roadmap 2.4): lo que el técnico declara
 * fuera del diagnóstico en POST /api/ot/{id}/insumos. Mismo contrato de líneas
 * libres que el diagnóstico (AD5: descripción + cantidad, sin catálogo).
 */
export interface InsumoSolicitud {
  observaciones?: string;
  insumos: InsumoLinea[];
}

/** Estados raíz del despacho de insumos (EstadoRequerimiento.java). */
export type EstadoRequerimiento = 'SOLICITADO' | 'ASIGNADO' | 'DESPACHADO' | 'ENTREGADO' | 'SIN_PROVEEDOR';

/**
 * Estados por oferta del despacho (OfertaInsumoEstado.java). El literal de
 * rechazo es `RECHAZADO` (nunca `RECHAZADA`); `CANCELADA` marca la oferta hermana
 * que perdió la aceptación atómica; `REEMPLAZADA`, la ganadora a la que el técnico
 * le quitó el pedido porque venció su ETA.
 */
export type OfertaInsumoEstado = 'PENDIENTE' | 'ACEPTADA' | 'RECHAZADO' | 'EXPIRADA' | 'CANCELADA' | 'REEMPLAZADA';

/** Un ETA incumplido que registró el servidor (solo consulta, sin sanción). */
export interface IncumplimientoInsumo {
  id: string;
  proveedorId: string;
  razonSocial: string;
  requerimientoId: string;
  etaMinutos: number;
  aceptadaEn: string;
  reemplazadoEn: string;
}

/**
 * Requerimiento de insumos tal como lo ve el proveedor (SolicitudInsumoApiResponse).
 * Las líneas son texto libre declarado por el técnico; no hay catálogo gestionado.
 */
export interface SolicitudInsumoResponse {
  id: string;
  otId: string;
  tecnicoId: string;
  estado: EstadoRequerimiento;
  observaciones?: string;
  items: InsumoLinea[];
  creadaEn?: string;
  expiraEn?: string;
  resueltaEn?: string;
  /** Minutos que el proveedor ganador prometio al aceptar. */
  etaMinutos?: number;
  /** Distancia en linea recta del proveedor ganador al lugar de la entrega. */
  distanciaKm?: number;
  aceptadaEn?: string;
  despachadaEn?: string;
  /** Radio de difusion vigente (10 a 25 km). */
  radioKm?: number;
  /** Precio total que cobra el proveedor ganador (COP). */
  precioTotal?: number;
}

/**
 * Oferta de insumos con su requerimiento embebido (OfertaInsumoApiResponse).
 * `requerimiento` puede venir en `null` cuando el endpoint responde la oferta de
 * forma aislada (p. ej. el rechazo), por eso el portal lo trata como opcional.
 */
export interface OfertaInsumoResponse {
  id: string;
  requerimientoId: string;
  proveedorId: string;
  estado: OfertaInsumoEstado;
  creadaEn?: string;
  expiraEn?: string;
  resueltaEn?: string;
  /** Distancia del proveedor al lugar de la entrega. */
  distanciaKm?: number;
  /** ETA sugerido a partir de esa distancia; el proveedor lo ajusta al aceptar. */
  etaSugeridoMinutos?: number;
  requerimiento: SolicitudInsumoResponse | null;
}

export interface DiagnosticoRequest {
  fallaDetectada?: string;
  diagnostico?: string;
  observaciones?: string;
  costoManoObra?: number;
  manoDeObra?: number;
  costoRepuestos?: number;
  repuestos?: number;
  /** Insumos que el técnico declara; viajan al despacho, no al JSON del diagnóstico (AD5). */
  insumos?: InsumoLinea[];
  tiempoEstimadoMinutos?: number;
  /** Con insumos, el presupuesto espera el precio de los proveedores. */
  presupuestoDiferido?: boolean;
}

export interface HistorialOtItem {
  estado: EstadoOt;
  actor?: ActorOt;
  fecha: string;
  motivo?: string;
  comentario?: string;
}

export interface OtRequest {
  categoriaServicio: CategoriaServicio;
  descripcionFalla: string;
  evidenciaUrls?: string[];
  direccion: string;
  barrio?: string;
  latitud: number;
  longitud: number;
  equipoMarca?: string;
  equipoModelo?: string;
}

export interface OtResponse {
  id: string;
  /**
   * Código legible de la OT (`OT-YYYY-####`). Es el identificador que se
   * muestra; el `id` queda para rutas y llamadas al backend.
   */
  codigo?: string;
  clienteId?: string;
  clienteNombre?: string;
  clienteTelefono?: string;
  tecnicoId?: string | null;
  tecnicoNombre?: string;
  tecnicoTelefono?: string;
  tecnicoFoto?: string;
  tecnicoReputacion?: number;
  categoriaServicio: CategoriaServicio;
  descripcionFalla: string;
  evidenciaUrls?: string[];
  direccion?: string;
  barrio?: string;
  punto?: Point;
  estado: EstadoOt;
  /** Opcional a propósito: los fixtures heredados no la traen; la UI usa `?? 'MEDIA'`. */
  prioridad?: Prioridad;
  diagnostico?: DiagnosticoRequest;
  presupuesto?: {
    aprobado: boolean;
    total: number;
    manoObra: number;
    manoDeObra?: number;
    repuestos: number;
    /** Los repuestos esperan el precio de los proveedores: no se puede aprobar aún. */
    repuestosPendientes?: boolean;
    /** Cargo fijo de diagnóstico (visita) notificado al aceptar el técnico. */
    cargoDiagnostico?: number;
    /** Cargo fijo de transporte/desplazamiento. */
    cargoTransporte?: number;
  };
  historial?: HistorialOtItem[];
  fechaCreacion?: string;
  fechaActualizacion?: string;
  radioBusquedaKm?: number;
  tiempoRestanteBroadcastSec?: number;
  /**
   * Auxiliar count declared when the offer was accepted (Ot.auxiliaresRequeridos).
   * Always present: the backend exposes it on every OT response, 0 by default,
   * and the mock DB literals carry it explicitly.
   */
  auxiliaresRequeridos: number;
  /**
   * WS5: estado del cobro de la visita tal como lo reporta el backend.
   *
   * Opcional a propósito: los fixtures del MockDb y las OTs de versiones
   * anteriores del backend no lo traen. La guarda real de la puerta de
   * desplazamiento vive en el servidor (409), así que la UI solo bloquea
   * cuando el servidor afirma explícitamente `false`.
   */
  visitaPagada?: boolean;
  /**
   * Tarifa de visita registrada por el backend (diagnóstico + traslado,
   * calculada por distancia al crear la OT). El cliente la ve en el desglose
   * de A7/A8; opcional porque fixtures y OTs antiguas no la traen.
   */
  tarifaVisita?: number;
  // Acta de Garantía y firma
  firmaClienteUrl?: string;
  actaGarantiaGenerada?: boolean;
  garantiaDias?: number;
  /**
   * Acta de garantía efectivamente FIRMADA y persistida (POST /api/ot/{id}/acta).
   *
   * `actaGenerada` no significa lo mismo que `actaFirmada`: lo primero es una
   * expectativa de la maqueta, lo segundo un hecho guardado en la base. El
   * código de verificación SOLO existe aquí y lo emite el servidor; nunca se
   * arma en el cliente a partir del id de la OT, porque sería reproducible por
   * cualquiera que pueda leer la orden.
   */
  actaFirmada?: boolean;
  actaCodigoVerificacion?: string;
  actaFirmadaEn?: string;
  // Calificación
  calificacion?: {
    estrellas: number;
    comentario?: string;
    fecha?: string;
  };
  /**
   * Instante (ISO-8601) en que el técnico confirmó su llegada al sitio.
   *
   * Opcional a propósito: la llegada es un HECHO y no una transición, así que
   * no hay estado del que deducirla. `undefined` mientras nadie la reporta.
   */
  llegadaEn?: string;
}

/**
 * Acta de garantía ya firmada y persistida (POST /api/ot/{otId}/acta).
 *
 * Existe como tipo propio y no como `firmaClienteUrl: string` porque el
 * código de verificación es la prueba: lo emite el servidor, es único y nunca
 * se arma en el cliente. Sin un 2xx real no hay `ActaGarantia`.
 */
export interface ActaGarantia {
  otId: string;
  codigoVerificacion: string;
  firmadaEn: string;
}

export interface OfertaTecnicoResponse {
  id: string;
  otId: string;
  ot: OtResponse;
  tecnicoId: string;
  distanciaKm: number;
  radioVigenteKm: number;
  segundosRestantes: number;
  estado: OfertaEstado;
  fechaCreacion: string;
}

export interface RegistrarPagoRequest {
  monto: number;
  medioPago: MedioPago;
}

export interface LiquidacionResponse {
  id: string;
  otId: string;
  /** Código legible de la OT liquidada; es lo que la UI muestra. */
  otCodigo?: string;
  tecnicoId: string;
  tecnicoNombre?: string;
  montoServicio: number;
  comision: number; // comisión de la plataforma (environment.commissionRate)
  estado: EstadoLiquidacion;
  medioPago: MedioPago;
  comprobanteUrl?: string;
  motivoRechazo?: string;
  fechaRegistro?: string;
  fechaVerificacion?: string;
  referenciaBancaria?: string;
  referenciaPago?: string;
  fechaCreacion?: string;
  /** Tiene foto o PDF del comprobante en el bucket. */
  tieneArchivo?: boolean;
  /** Quién aprobó; `REVOCADA` si se retiró la aprobación. */
  aprobadaPor?: 'SISTEMA' | 'PERSONA' | 'REVOCADA';
}

export interface DisputaResponse {
  id: string;
  otId: string;
  /** Código legible de la OT en disputa; es lo que la UI muestra. */
  otCodigo?: string;
  clienteNombre?: string;
  tecnicoNombre?: string;
  motivo: string;
  estado: EstadoDisputa;
  resolucion?: string;
  fechaApertura?: string;
  fechaResolucion?: string;
  resueltoPor?: string;
  adminResponsable?: string;
}

export interface LeadCotizacion {
  id: string;
  empresa: string;
  contacto: string;
  correo: string;
  telefono: string;
  categoriaServicio: CategoriaServicio;
  cantidadEquipos: number;
  descripcion: string;
  fecha: string;
  atendido: boolean;
}

export interface MetricasAdminResponse {
  serviciosEnEjecucion: number;
  tecnicosVerificados: number;
  tecnicosDisponibles: number;
  tiempoPromedioRespuestaMin: number;
  incidenciasActivas: number;
  totalRecaudoMesCop: number;
  comisionesMesCop: number;
  distribucionCategorias: { categoria: CategoriaServicio; cantidad: number; porcentaje: number }[];
  historicoSemanal: { dia: string; completadas: number; canceladas: number }[];
}
