import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable, of, timer } from 'rxjs';
import { NgTemplateOutlet } from '@angular/common';
import {
  IonButton,
  IonCard,
  IonCardContent,
  IonHeader,
  IonIcon,
  IonLabel,
  IonRefresher,
  IonSegment,
  IonSegmentButton,
  IonToolbar,
  IonInput,
} from '@ionic/angular';
import { avisarErrorAccion } from '@core/alertas/mensaje-error';
import { DocumentoTecnico, LiquidacionResponse, TipoDocumentoTecnico } from '@core/models/common.models';
import { LiquidacionApi } from '@core/service/liquidacion-api';
import { ResumenVigencia, resumenVigencia } from '@core/service/documentos-vigencia';
import { cargarTecnicoAutenticado } from '@core/service/tecnico-sesion';
import { TecnicosApi } from '@core/service/tecnicos-api';
import {
  documentoLabel,
  estadoLiquidacionLabel,
  estadoValidacionLabel,
  medioPagoLabel,
} from '@core/ui/labels';
import { crearAbridorArchivos } from '@core/ui/abrir-archivo';
import { ContenidoRecargaComponent, RecargarDirective } from '../../shared/recargar';
import { MobileToastService } from '../../core/toast.service';
import { DocumentoFormComponent, DeclaracionDocumento, OpcionTipoDocumento } from '../../shared/ui/documento-form/documento-form';
import { DocumentoVista, DocumentosListaComponent } from '../../shared/ui/documentos-lista/documentos-lista';
import { EmptyStateComponent } from '../../shared/ui/empty-state/empty-state';
import { SelectorArchivoComponent } from '../../shared/ui/selector-archivo/selector-archivo';
import { ErrorAlertComponent } from '../../shared/ui/error-alert/error-alert';
import { MarcaBarraComponent } from '../../shared/ui/marca-barra/marca-barra';
import { PageComponent } from '../../shared/ui/page/page';
import { SkeletonComponent } from '../../shared/ui/skeleton/skeleton';

/**
 * B5 — Gestión del técnico: liquidaciones + documentos en un solo tab.
 *
 * Lee `GET /api/tecnicos/me/liquidaciones` (el backend resuelve el técnico del
 * JWT, así que no se envía ningún id). Es de solo lectura a propósito: el
 * número de referencia de la consignación se envía desde aquí junto con su comprobante;
 * la app sirve para que el técnico sepa cuánto debe y en qué estado está cada servicio.
 *
 * Los documentos de validación viven acá junto a la plata (petición del dueño
 * 2026-11-23): el perfil queda para identidad y especialidades. Los documentos
 * van primero (lo que el técnico necesita para operar) y las liquidaciones en un
 * plegable; lo urgente de cada bloque (deuda por consignar, documentos vencidos)
 * se avisa arriba, fuera del plegable.
 *
 * El técnico declara sus documentos desde la app (tipo, fechas y, si quiere, el archivo
 * JPG, PNG o PDF) y puede adjuntarlo o reemplazarlo después. La consignación se envía con
 * el comprobante (foto o PDF) **y** la referencia: primero se sube el archivo y solo si sale
 * bien se envía la referencia.
 *
 * El endpoint ya devuelve `otCodigo`, así que la lista se lee sin mostrar UUID.
 */
/** Tras enviar, cuándo se vuelve a mirar si ya quedó aprobada. */
const REVISAR_APROBACION_MS = 4000;

/** Orden de la lista: primero lo que te pide acción. */
const PRIORIDAD_ESTADO: Record<LiquidacionResponse['estado'], number> = {
  RECHAZADA: 0,
  PENDIENTE_CONSIGNACION: 1,
  EN_VERIFICACION: 2,
  APROBADA: 3,
};

@Component({
  selector: 'app-liquidaciones-tecnico',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    NgTemplateOutlet,
    IonButton,
    IonInput,
    IonCard,
    IonCardContent,
    IonHeader,
    IonIcon,
    PageComponent,
    DocumentoFormComponent,
    DocumentosListaComponent,
    SelectorArchivoComponent,
    IonLabel,
    IonRefresher,
    IonSegment,
    IonSegmentButton,
    IonToolbar,
    RecargarDirective,
    ContenidoRecargaComponent,
    SkeletonComponent,
    ErrorAlertComponent,
    EmptyStateComponent,
    MarcaBarraComponent,
  ],
  templateUrl: './liquidaciones-tecnico.page.html',
})
export class LiquidacionesTecnicoPage implements OnInit {
  private readonly tecnicosApi = inject(TecnicosApi);
  private readonly liquidacionApi = inject(LiquidacionApi);
  private readonly toast = inject(MobileToastService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  /** Tipos que el técnico puede declarar (el heredado `ANTECEDENTES` ya no se ofrece). */
  readonly tiposDocumento: readonly OpcionTipoDocumento[] = (
    [
      'CEDULA',
      'ANTECEDENTES_POLICIA',
      'CERTIFICACION_CONTE',
      'CERTIFICACION_SENA',
      'MATRICULA_CONTE',
      'RUT',
      'OTRO',
    ] as const
  ).map((valor) => ({ valor, etiqueta: documentoLabel(valor) }));

  private readonly tecnicoId = signal<string | null>(null);
  /** Abren el archivo propio con un enlace temporal (se pide al tocar, nunca se guarda). */
  readonly archivos = crearAbridorArchivos((mensaje) => void this.toast.error('No se pudo abrir el archivo', mensaje));
  readonly comprobantesAbiertos = crearAbridorArchivos((mensaje) => void this.toast.error('No se pudo abrir el archivo', mensaje));

  /** Estado de validación de la cuenta: con la cuenta aprobada ya no se reemplazan archivos. */
  readonly estadoCuenta = signal<string | undefined>(undefined);
  /** Id del documento al que se está subiendo un archivo (bloquea dobles toques). */
  readonly adjuntandoDocumento = signal<string | null>(null);
  /** Comprobante elegido por liquidación, todavía sin subir. */
  private readonly comprobantes = signal<Record<string, File>>({});
  /** Qué parte de Gestión se ve: el dinero (por defecto) o los documentos. */
  readonly vista = signal<'comisiones' | 'documentos'>('comisiones');
  readonly mostrarFormulario = signal(false);
  readonly guardandoDocumento = signal(false);
  readonly liquidacionesAbiertas = signal(false);
  /** Referencia escrita por liquidación, y la que se está enviando. */
  private readonly referencias = signal<Record<string, string>>({});
  readonly enviando = signal<string | null>(null);

  private readonly lista = signal<LiquidacionResponse[]>([]);

  /**
   * Lo que pide acción va primero (por consignar o rechazada), luego lo que se revisa
   * y al final lo aprobado; dentro de cada grupo, lo más reciente arriba. Antes la
   * consignación activa quedaba al fondo y había que recorrer todo el historial.
   */
  readonly liquidaciones = computed(() =>
    [...this.lista()].sort(
      (a, b) =>
        PRIORIDAD_ESTADO[a.estado] - PRIORIDAD_ESTADO[b.estado] ||
        (b.fechaRegistro ?? '').localeCompare(a.fechaRegistro ?? ''),
    ),
  );

  /** Las que esperan tu consignación: van a la vista, arriba, sin abrir nada. */
  readonly porAtender = computed(() => this.liquidaciones().filter((liq) => this.pideReferencia(liq)));

  /** El resto (en verificación y aprobadas) queda en el plegable como historial. */
  readonly historial = computed(() => this.liquidaciones().filter((liq) => !this.pideReferencia(liq)));
  readonly cargando = signal(true);
  readonly fallo = signal(false);

  /** Documentos de validación del técnico (antes vivían en el perfil). */
  readonly documentos = signal<DocumentoTecnico[]>([]);

  readonly documentosVista = computed<DocumentoVista[]>(() =>
    this.documentos().map((documento) => ({
      id: documento.id,
      titulo: documento.tipo ? documentoLabel(documento.tipo) : documento.nombre,
      expedicion: documento.fechaExpedicion,
      vencimiento: documento.fechaVencimiento,
      estadoTexto: estadoValidacionLabel(documento.estadoValidacion),
      estadoTono: this.tonoDocumento(documento) as DocumentoVista['estadoTono'],
      observaciones: documento.observaciones,
      tieneArchivo: !!documento.tieneArchivo,
    })),
  );

  readonly resumenDocumentos = computed<ResumenVigencia>(() =>
    resumenVigencia(this.documentos().map((d) => ({ fechaVencimiento: d.fechaVencimiento }))),
  );

  /** Comisión que el técnico todavía tiene que consignar. */
  readonly porConsignar = computed(() =>
    this.liquidaciones()
      .filter((liq) => liq.estado === 'PENDIENTE_CONSIGNACION')
      .reduce((total, liq) => total + (liq.comision ?? 0), 0),
  );

  readonly enVerificacion = computed(
    () => this.liquidaciones().filter((liq) => liq.estado === 'EN_VERIFICACION').length,
  );
  readonly aprobadas = computed(
    () => this.liquidaciones().filter((liq) => liq.estado === 'APROBADA').length,
  );

  ngOnInit(): void {
    this.cargar();
    this.cargarDocumentos();
  }

  private cargarDocumentos(): void {
    this.tecnicosApi.getMisDocumentos().subscribe({
      next: (documentos) => this.documentos.set(documentos),
      error: () => this.documentos.set([]),
    });
  }

  cambiarVista(valor: unknown): void {
    if (valor === 'comisiones' || valor === 'documentos') this.vista.set(valor);
  }

  /** La acción del resumen: lleva a la tarjeta que tiene el comprobante y la referencia. */
  irAEnviarComprobante(): void {
    const destino = this.host.nativeElement.querySelector('[data-testid="seccion-por-consignar"]') as HTMLElement | null;
    destino?.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
  }

  alternarFormulario(): void {
    this.mostrarFormulario.update((abierto) => !abierto);
  }

  alternarLiquidaciones(): void {
    this.liquidacionesAbiertas.update((abiertas) => !abiertas);
  }

  /** "1 vencido y 2 por vencer", para el aviso de arriba. */
  textoAvisoDocumentos(resumen: ResumenVigencia): string {
    const partes: string[] = [];
    if (resumen.vencidos > 0) {
      partes.push(`${resumen.vencidos} ${resumen.vencidos === 1 ? 'vencido' : 'vencidos'}`);
    }
    if (resumen.porVencer > 0) {
      partes.push(`${resumen.porVencer} por vencer`);
    }
    return `Tienes ${partes.join(' y ')}. Renuévalos para no perder la validación.`;
  }

  declararDocumento(declaracion: DeclaracionDocumento): void {
    const tecnicoId = this.tecnicoId();
    if (!declaracion.fechaExpedicion) {
      void this.toast.warning('Falta la fecha de expedición', 'Indica cuándo se expidió el documento.');
      return;
    }
    if (!tecnicoId) {
      void this.toast.error('No pudimos declarar el documento', 'No encontramos tu perfil de técnico.');
      return;
    }
    if (this.guardandoDocumento()) return;

    this.guardandoDocumento.set(true);
    if (declaracion.archivo) {
      this.declararConArchivo(tecnicoId, declaracion, declaracion.archivo);
      return;
    }
    // Sin archivo: el flujo de siempre (tipo y fechas; el archivo se adjunta después desde la lista).
    this.tecnicosApi
      .subirDocumento(
        tecnicoId,
        declaracion.tipo as TipoDocumentoTecnico,
        '',
        declaracion.fechaExpedicion,
        declaracion.fechaVencimiento,
      )
      .subscribe({
        next: () => {
          this.guardandoDocumento.set(false);
          this.mostrarFormulario.set(false);
          this.cargarDocumentos();
          void this.toast.success('Documento declarado', 'Un administrador va a revisar tu expediente.');
        },
        error: (err: Error) => {
          this.guardandoDocumento.set(false);
          void avisarErrorAccion(this.toast, 'No se pudo declarar el documento', err);
        },
      });
  }

  /**
   * Crea el documento y luego sube el archivo. Si el archivo falla, el documento ya existe:
   * queda «Sin archivo» y se adjunta desde la lista (no se vuelve a declarar).
   */
  private declararConArchivo(tecnicoId: string, declaracion: DeclaracionDocumento, archivo: File): void {
    this.tecnicosApi
      .declararDocumento(
        tecnicoId,
        declaracion.tipo as TipoDocumentoTecnico,
        declaracion.fechaExpedicion as string,
        declaracion.fechaVencimiento,
      )
      .subscribe({
        next: (documento) => {
          this.tecnicosApi.subirArchivoDocumento(documento.id, archivo).subscribe({
            next: () => {
              this.terminarDeclaracion();
              void this.toast.success('Documento declarado', 'Subimos tu archivo. Un administrador va a revisar tu expediente.');
            },
            error: (err: Error) => {
              this.terminarDeclaracion();
              void avisarErrorAccion(this.toast, 'Documento declarado, pero no se subió el archivo', err);
            },
          });
        },
        error: (err: Error) => {
          this.guardandoDocumento.set(false);
          void avisarErrorAccion(this.toast, 'No se pudo declarar el documento', err);
        },
      });
  }

  private terminarDeclaracion(): void {
    this.guardandoDocumento.set(false);
    this.mostrarFormulario.set(false);
    this.cargarDocumentos();
  }

  verArchivo(id: string): void {
    this.archivos.abrir(id, () => this.tecnicosApi.getMiArchivoDocumento(id));
  }

  verComprobante(liq: LiquidacionResponse): void {
    this.comprobantesAbiertos.abrir(liq.id, () => this.liquidacionApi.getMiArchivoComprobante(liq.id));
  }

  /** Adjunta (o reemplaza) el archivo de un documento que ya está en la lista. */
  adjuntarArchivoDocumento(evento: { id: string; archivo: File }): void {
    if (this.adjuntandoDocumento() !== null) return;
    this.adjuntandoDocumento.set(evento.id);
    this.tecnicosApi.subirArchivoDocumento(evento.id, evento.archivo).subscribe({
      next: () => {
        this.adjuntandoDocumento.set(null);
        this.cargarDocumentos();
        void this.toast.success('Archivo adjuntado', 'Un administrador lo va a revisar.');
      },
      error: (err: Error) => {
        this.adjuntandoDocumento.set(null);
        void avisarErrorAccion(this.toast, 'No se pudo adjuntar el archivo', err);
      },
    });
  }

  referenciaDe(id: string): string {
    return this.referencias()[id] ?? '';
  }

  escribirReferencia(id: string, valor: string): void {
    this.referencias.update((actuales) => ({ ...actuales, [id]: valor }));
  }

  /** Pendiente o rechazada: son las que esperan que el técnico mande la referencia. */
  pideReferencia(liq: LiquidacionResponse): boolean {
    return liq.estado === 'PENDIENTE_CONSIGNACION' || liq.estado === 'RECHAZADA';
  }

  /** Comprobante elegido para esa liquidación y todavía sin subir. */
  archivoDe(id: string): File | null {
    return this.comprobantes()[id] ?? null;
  }

  elegirComprobante(id: string, archivo: File): void {
    this.comprobantes.update((actuales) => ({ ...actuales, [id]: archivo }));
  }

  quitarComprobante(id: string): void {
    this.comprobantes.update(({ [id]: _quitado, ...resto }) => resto);
  }

  /** Hace falta el comprobante (elegido ahora o ya cargado antes) **y** la referencia. */
  puedeEnviar(liq: LiquidacionResponse): boolean {
    return !!this.referenciaDe(liq.id).trim() && (!!this.archivoDe(liq.id) || !!liq.tieneArchivo);
  }

  /**
   * Primero el archivo y solo si sale bien la referencia. Si el archivo sube y la referencia falla,
   * se recarga: la liquidación ya trae `tieneArchivo` y el reintento envía solo la referencia.
   */
  enviarReferencia(liq: LiquidacionResponse): void {
    const referencia = this.referenciaDe(liq.id).trim();
    if (!this.puedeEnviar(liq) || this.enviando()) return;
    const archivo = this.archivoDe(liq.id);
    this.enviando.set(liq.id);
    const subida$: Observable<unknown> = archivo
      ? this.liquidacionApi.subirArchivoComprobante(liq.id, archivo)
      : of(null);
    subida$.subscribe({
      next: () => {
        if (archivo) this.quitarComprobante(liq.id);
        this.enviarReferenciaYa(liq, referencia);
      },
      error: (err: Error) => {
        this.enviando.set(null);
        void avisarErrorAccion(this.toast, 'No pudimos subir el comprobante', err);
      },
    });
  }

  private enviarReferenciaYa(liq: LiquidacionResponse, referencia: string): void {
    this.liquidacionApi.subirComprobante(liq.id, referencia, referencia).subscribe({
      next: () => {
        this.enviando.set(null);
        this.escribirReferencia(liq.id, '');
        this.cargar();
        void this.toast.success('Consignación enviada', 'Estamos revisando tu comprobante.');
        // Con la aprobación automática encendida, el servidor la aprueba en segundos:
        // se vuelve a mirar sin que tengas que deslizar.
        timer(REVISAR_APROBACION_MS)
          .pipe(takeUntilDestroyed(this.destroyRef))
          .subscribe(() => this.cargar(undefined, true));
      },
      error: (err: Error) => {
        this.enviando.set(null);
        this.cargar();
        void avisarErrorAccion(this.toast, 'No pudimos enviar la referencia', err);
      },
    });
  }

  /** Pull-to-refresh compartido (`cdRecargar`): emite al terminar la carga, con éxito o sin él. */
  readonly recargar = (): Observable<unknown> =>
    new Observable<void>((suscriptor) => {
      this.cargar(() => {
        suscriptor.next();
        suscriptor.complete();
      });
    });

  reintentar(): void {
    this.cargar();
  }

  /** `silencioso`: refresco en segundo plano, sin skeleton (no borra lo que se ve). */
  private cargar(alTerminar?: () => void, silencioso = false): void {
    if (!silencioso) this.cargando.set(true);
    this.fallo.set(false);
    cargarTecnicoAutenticado(
      this.tecnicosApi,
      (tecnico) => {
        if (!tecnico) {
          this.fallar(alTerminar);
          return;
        }
        this.tecnicoId.set(tecnico.id);
        this.estadoCuenta.set(tecnico.estadoValidacion);
        this.liquidacionApi.getLiquidacionesPorTecnico(tecnico.id).subscribe({
          next: (lista) => {
            this.lista.set(lista);
            this.cargando.set(false);
            alTerminar?.();
          },
          error: () => this.fallar(alTerminar),
        });
      },
      () => this.fallar(alTerminar),
    );
  }

  private fallar(alTerminar?: () => void): void {
    // El error no borra la lista previa: si había datos, se quedan en pantalla.
    this.fallo.set(true);
    this.cargando.set(false);
    alTerminar?.();
  }

  etiquetaEstado(estado: LiquidacionResponse['estado']): string {
    return estadoLiquidacionLabel(estado);
  }

  /** Qué pasa con el comprobante enviado. «Ya puedes trabajar» solo si no queda nada que bloquee. */
  notaRevision(liq: LiquidacionResponse): string | null {
    if (liq.estado === 'EN_VERIFICACION') {
      return 'Estamos revisando tu comprobante. Desliza hacia abajo para actualizar.';
    }
    const libre = this.liquidaciones().every((otra) => otra.estado === 'APROBADA');
    return liq.estado === 'APROBADA' && libre ? 'Aprobado, ya puedes trabajar.' : null;
  }

  etiquetaMedio(medio?: LiquidacionResponse['medioPago']): string {
    return medio ? medioPagoLabel(medio) : '—';
  }

  /** Tono del chip, con las clases `cd-chip--*` del sistema de diseño. */
  tonoEstado(estado: LiquidacionResponse['estado']): string {
    switch (estado) {
      case 'APROBADA':
        return 'ok';
      case 'RECHAZADA':
        return 'cerrada';
      case 'EN_VERIFICACION':
        return 'curso';
      default:
        return 'espera';
    }
  }

  fecha(iso?: string): string {
    if (!iso) {
      return '—';
    }
    const fecha = new Date(iso);
    return Number.isNaN(fecha.getTime())
      ? '—'
      : fecha.toLocaleDateString('es-CO', { day: '2-digit', month: 'short', year: 'numeric' });
  }

  /** Montos sin decimales: el COP no se usa con centavos en la operación. */
  cop(valor?: number): string {
    return (valor ?? 0).toLocaleString('es-CO', { maximumFractionDigits: 0 });
  }

  etiquetaDocumento(tipo: TipoDocumentoTecnico): string {
    return documentoLabel(tipo);
  }

  tonoDocumento(documento: DocumentoTecnico): string {
    switch (documento.estadoValidacion) {
      case 'APROBADO':
        return 'ok';
      case 'RECHAZADO':
      case 'SUSPENDIDO':
        return 'cerrada';
      default:
        return 'espera';
    }
  }
}
