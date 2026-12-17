import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  OnInit,
  ViewChild,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { finalize, Subscription, Observable, tap, of } from 'rxjs';
import {
  IonBackButton,
  IonButton,
  IonButtons,
  IonCard,
  IonCardContent,
  IonContent,
  IonFooter,
  IonHeader,
  IonIcon,
  IonSpinner,
  IonToolbar,
  IonRefresher,
} from '@ionic/angular';
import { avisarErrorAccion } from '@core/alertas/mensaje-error';
import { ApiConfig } from '@core/service/api.config';
import { MockDbService } from '@core/service/mock-db.service';
import { OtApi } from '@core/service/ot-api';
import { cargarOtDesdeRuta, otDesdeFuente, CargaOtEstado } from '@core/service/ot-carga';
import { pollVisibleTab } from '@core/service/visible-tab-polling';
import { ETIQUETA_ESTADO_OT, tonoEstadoOt } from '@core/service/estado-ot';
import { SseService } from '@core/service/sse.service';
import {
  ActaGarantia,
  EstadoOt,
  OtResponse,
  TarifaEstimadaResponse,
} from '@core/models/common.models';
import { MobileToastService } from '../../core/toast.service';
import { ContenidoRecargaComponent, RecargarDirective } from '../../shared/recargar';

/**
 * The acta registration conflict (409) is a lifecycle clash — the OT is not
 * FINALIZADA or the acta was already signed; retrying does not help. The 400
 * is an unreadable signature; the 403 is someone else's OT. Each gets copy
 * that says what to do, never the raw backend message.
 */
const MENSAJES_ACTA: Record<number, string> = {
  409: 'El acta ya quedó registrada o la orden no está finalizada todavía. Actualiza la pantalla para ver el estado actual.',
  400: 'La firma no es válida: vuelve a dibujarla y registra el acta de nuevo.',
  403: 'Esta orden no te pertenece, así que no puedes firmar su acta.',
};

/**
 * A8 — Payment and warranty acta (client).
 *
 * Replicates the web contract (pago-acta-page) with deliberate differences:
 *
 * - The payment-method selector is GONE: no endpoint ever received it, so
 *   mobile does not render a control that pretends to record a payment. The
 *   screen's only write action is registering the warranty acta.
 * - The visit tariff is NOT queried here (same as A7): the row shows
 *   "Por confirmar" and the total keeps the web formula,
 *   (presupuesto.total || 0) + (estimacion?.tarifa ?? 0), so the apps do not
 *   diverge if the estimate is ever published.
 * - The CTA is disabled while the OT is not FINALIZADA and a banner says
 *   why; the server still enforces the rule (FINALIZADA or 409). The web
 *   kept the button enabled and let the 409 teach the user; mobile prefers
 *   the honest upfront explanation.
 * - The button reads "Registrar acta de garantía": nothing is downloaded,
 *   so nothing pretends to be.
 *
 * Everything else is replicated: load with banner + Retry, SSE with a 25 s
 * poll fallback, read-only amounts with es-CO formatting, the commission
 * split, the legal clause verbatim from the web, and a success that only
 * shows the server's verification code.
 */
import { ErrorAlertComponent } from '../../shared/ui/error-alert/error-alert';
import { SkeletonComponent } from '../../shared/ui/skeleton/skeleton';
import { etiquetaSaldo, saldoSinVisita } from '../../shared/orden-reglas';
import { DesgloseComponent, DesgloseFila, DesgloseTotal } from '../../shared/ui/desglose/desglose';
import { PagoWompiComponent } from '../../shared/ui/pago-wompi/pago-wompi';

@Component({
  selector: 'app-pago-acta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    SkeletonComponent,
    ErrorAlertComponent,
    DesgloseComponent,
    PagoWompiComponent,
    IonRefresher,
    RecargarDirective,
    ContenidoRecargaComponent,
    IonBackButton,
    IonButton,
    IonButtons,
    IonCard,
    IonCardContent,
    IonContent,
    IonFooter,
    IonHeader,
    IonIcon,
    IonSpinner,
    IonToolbar,
  ],
  templateUrl: './pago-acta.page.html',
})
export class PagoActaPage implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly otApi = inject(OtApi);
  private readonly apiConfig = inject(ApiConfig);
  private readonly mockDb = inject(MockDbService);
  private readonly sse = inject(SseService);
  private readonly toast = inject(MobileToastService);
  private readonly destroyRef = inject(DestroyRef);

  canvasRef?: ElementRef<HTMLCanvasElement>;

  /**
   * El lienzo vive dentro de `@if (ot())`: contra el servidor aparece después de
   * la vista, así que el contexto se prepara cuando el elemento llega.
   */
  @ViewChild('signatureCanvas')
  set lienzo(ref: ElementRef<HTMLCanvasElement> | undefined) {
    this.canvasRef = ref;
    this.ctx = ref?.nativeElement.getContext('2d') ?? null;
    if (this.ctx) {
      this.ctx.strokeStyle = '#22d3ee';
      this.ctx.lineWidth = 2.5;
      this.ctx.lineCap = 'round';
    }
  }

  readonly otId = signal('');
  private readonly _otRemoto = signal<OtResponse | undefined>(undefined);

  /** Load state: the failure is ALWAYS visible (with Retry). */
  private cargaOtEstado: CargaOtEstado | null = null;

  /** In mock mode reads the MockDb; against the backend uses the API-loaded OT. */
  readonly ot = otDesdeFuente(this.apiConfig, this.mockDb, this.otId, this._otRemoto);

  /**
   * Visit tariff: reads the fee already recorded on the OT (`tarifaVisita`,
   * diagnóstico + traslado). This screen never queries the estimator.
   */
  readonly estimacion = signal<TarifaEstimadaResponse | null>(null);

  /** Tarifa de visita real registrada en la OT. */
  readonly tarifaVisita = computed<number | null>(() => {
    const registrada = this.ot()?.tarifaVisita;
    if (registrada != null) return registrada;
    return this.estimacion()?.tarifa ?? null;
  });

  /** Repair budget + recorded visit tariff. */
  readonly totalMonto = computed<number>(
    () => (this.ot()?.presupuesto?.total || 0) + (this.tarifaVisita() ?? 0),
  );

  readonly visitaPagada = computed<boolean>(() => this.ot()?.visitaPagada === true);

  readonly saldoSinVisita = saldoSinVisita;
  readonly etiquetaSaldo = etiquetaSaldo;
  /** Lo ya pagado por la visita y lo que falta por pagar del servicio. */
  readonly visitaAbonada = computed<number>(() =>
    this.visitaPagada() ? (this.tarifaVisita() ?? 0) : 0,
  );
  readonly saldoPendiente = computed<number>(() => this.totalMonto() - this.visitaAbonada());

  readonly visitaPendienteDePago = computed<boolean>(() => {
    const orden = this.ot();
    return orden?.estado === 'ASIGNADA' && orden.visitaPagada === false;
  });

  /** As the mapper always sets both, keep the A7 order: manoObra wins. */
  readonly manoObra = computed<number | null>(() => {
    const presupuesto = this.ot()?.presupuesto;
    return presupuesto ? (presupuesto.manoObra ?? presupuesto.manoDeObra ?? 0) : null;
  });

  readonly visitaLabel = computed<string>(() => {
    const tarifa = this.tarifaVisita();
    return tarifa == null ? 'Por confirmar' : this.formatoMoneda(tarifa);
  });

  readonly manoObraLabel = computed<string>(() => {
    const valor = this.manoObra();
    return valor === null ? 'Por confirmar' : this.formatoMoneda(valor);
  });

  readonly repuestosLabel = computed<string>(() => {
    const presupuesto = this.ot()?.presupuesto;
    return presupuesto ? this.formatoMoneda(presupuesto.repuestos) : 'Por confirmar';
  });

  /** Filas del desglose compartido (la visita lleva su estado de cobro en un chip). */
  readonly desgloseFilas = computed<DesgloseFila[]>(() => {
    const orden = this.ot();
    const notasVisita: NonNullable<DesgloseFila['notas']> = [
      {
        texto:
          this.tarifaVisita() !== null
            ? 'Tarifa por distancia registrada en la orden'
            : 'El cargo de visita se confirma con el técnico',
      },
    ];
    const visita: DesgloseFila = {
      nombre: 'Visita: diagnóstico y traslado',
      valor: this.visitaLabel(),
      valorTestId: 'costo-visita',
      visita: true,
      notas: notasVisita,
    };
    if (this.visitaPendienteDePago()) {
      visita.estado = { texto: 'Pendiente', tono: 'espera' };
      notasVisita.push({
        texto: 'El técnico no inicia el desplazamiento hasta que se registre el pago.',
        tono: 'aviso',
      });
    } else if (this.visitaPagada()) {
      visita.estado = { texto: 'Pagada', tono: 'ok' };
      if (orden?.estado === 'ASIGNADA') {
        notasVisita.push({ texto: 'El técnico ya puede desplazarse.', tono: 'ok' });
      }
    }
    return [
      visita,
      {
        nombre: 'Mano de obra certificada',
        valor: this.manoObraLabel(),
        valorTestId: 'costo-mano-obra',
        notas:
          this.manoObra() === null
            ? [{ texto: 'El técnico todavía no cargó el presupuesto', testId: 'presupuesto-pendiente' }]
            : [],
      },
      {
        nombre: 'Repuestos y materiales',
        valor: this.repuestosLabel(),
        valorTestId: 'costo-repuestos',
        notas: [{ texto: 'Repuestos declarados por el técnico' }],
      },
    ];
  });

  readonly desgloseTotal = computed<DesgloseTotal>(() => ({
    etiqueta: 'Total del servicio',
    valor: this.formatoTotal(this.totalMonto()),
    valorTestId: 'costo-total',
  }));

  private readonly hayAbono = computed<boolean>(() => {
    const orden = this.ot();
    return !!orden && this.visitaAbonada() > 0 && saldoSinVisita(orden, this.tarifaVisita()) !== null;
  });

  readonly desgloseAbonada = computed(() =>
    this.hayAbono()
      ? {
          nombre: 'Visita ya pagada',
          valor: this.formatoMoneda(this.visitaAbonada()),
          testId: 'visita-abonada',
        }
      : null,
  );

  readonly desgloseSaldo = computed<DesgloseTotal | null>(() => {
    const orden = this.ot();
    if (!orden || !this.hayAbono()) return null;
    return {
      etiqueta: etiquetaSaldo(orden),
      valor: this.formatoTotal(this.saldoPendiente()),
      valorTestId: 'saldo-pendiente',
      testId: 'saldo-por-pagar',
    };
  });

  /** The acta is only registerable once the technician finalized the job. */
  readonly esFinalizada = computed<boolean>(() => this.ot()?.estado === 'FINALIZADA');

  /** Fallback poll when SSE gives up; `null` while the stream is alive. */
  private suscripcionRespaldo: Subscription | null = null;

  readonly hasFirma = signal<boolean>(false);

  /**
   * Acta already registered, exactly as the server returned it. While it is
   * `null` there is NO acta: the screen never invents a verification code.
   */
  readonly acta = signal<ActaGarantia | null>(null);

  /** Firmada ahora o en una visita anterior: la orden también lo registra. */
  readonly actaRegistrada = computed<boolean>(
    () => this.acta() !== null || this.ot()?.actaFirmada === true,
  );

  readonly codigoActa = computed<string | null>(
    () => this.acta()?.codigoVerificacion ?? this.ot()?.actaCodigoVerificacion ?? null,
  );

  /** Request in flight: disables the CTA and blocks double submission. */
  readonly guardando = signal<boolean>(false);

  private isDrawing = false;
  /** Con un trazo en curso no se recarga: el gesto es de la firma. */
  readonly firmando = signal(false);
  private ctx: CanvasRenderingContext2D | null = null;

  /** Header back: returns to the OT (or the panel if no id yet). */
  readonly backHref = computed(() =>
    this.otId() ? `/cliente/ot/${this.otId()}` : '/cliente/panel',
  );

  readonly categoriaLabel = computed<string>(
    () => this.ot()?.categoriaServicio.replace('_', ' ') ?? '',
  );

  /** Deslizar: trae la orden de nuevo; lo escrito en pantalla se conserva. */
  readonly recargar = (): Observable<unknown> => {
    // Con la carga inicial fallida, deslizar es reintentar: así se quita el aviso.
    if (this.otErrorCarga()) {
      this.reintentarCargaOt();
      return of(null);
    }
    return this.otApi.getOtById(this.otId()).pipe(tap((orden) => this._otRemoto.set(orden)));
  };

  ngOnInit(): void {
    this.cargaOtEstado = cargarOtDesdeRuta(
      this.route,
      this.otApi,
      (id) => {
        this.otId.set(id);
        this.escucharCambiosDeEstado(id);
      },
      (orden) => this._otRemoto.set(orden),
    );
  }


  /** Copy of the load failure; null while there is no failure. */
  otErrorCarga(): string | null {
    return this.cargaOtEstado?.error() ?? null;
  }

  /** `true` while there is no OT nor error to show (initial load running). */
  cargandoInicial(): boolean {
    return !this.ot() && !this.otErrorCarga();
  }

  reintentarCargaOt(): void {
    this.cargaOtEstado?.reintentar();
  }

  private recargarOt(): void {
    this.otApi.getOtById(this.otId()).subscribe({
      next: (orden) => this._otRemoto.set(orden),
      // Silent reload (SSE or fallback): keep what the screen shows.
      error: () => undefined,
    });
  }

  /**
   * Live update: reload the OT when the backend pushes a change for the
   * same order. Silent by design; if the stream gives up, the fallback poll
   * takes over.
   */
  private escucharCambiosDeEstado(id: string): void {
    this.sse
      .abrirOtStream(id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (payload) => {
          if (payload.otId !== this.otId()) return;
          this.recargarOt();
        },
        error: () => this.iniciarPollDeRespaldo(),
      });
  }

  /** Stream plan B: refresh the OT every 25 s (visible tab only). */
  private iniciarPollDeRespaldo(): void {
    if (this.suscripcionRespaldo) return;
    this.suscripcionRespaldo = pollVisibleTab()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.recargarOt());
  }

  formatoMoneda(valor: number): string {
    return `$ ${valor.toLocaleString('es-CO')}`;
  }

  formatoTotal(valor: number): string {
    return `$ ${valor.toLocaleString('es-CO')} COP`;
  }

  etiquetaEstado(estado: EstadoOt): string {
    return ETIQUETA_ESTADO_OT[estado];
  }

  tonoEstado(estado: EstadoOt): 'ok' | 'curso' | 'espera' | 'cerrada' {
    return tonoEstadoOt(estado);
  }

  /** Bottom CTA: back to the OT tracking screen. */
  volver(): void {
    if (!this.otId()) return;
    void this.router.navigate(['/cliente/ot', this.otId()]);
  }

  // --- Signature canvas (Pointer Events) -----------------------------------

  startDrawing(e: PointerEvent): void {
    if (!this.ctx || !this.canvasRef) return;
    this.isDrawing = true;
    this.firmando.set(true);
    const { x, y } = this.posicionEnCanvas(e);
    this.ctx.beginPath();
    this.ctx.moveTo(x, y);
  }

  draw(e: PointerEvent): void {
    if (!this.isDrawing || !this.ctx || !this.canvasRef) return;
    const { x, y } = this.posicionEnCanvas(e);
    this.ctx.lineTo(x, y);
    this.ctx.stroke();
    this.hasFirma.set(true);
  }

  stopDrawing(): void {
    this.isDrawing = false;
    this.firmando.set(false);
  }

  /**
   * Maps client coordinates into the canvas backing store. The canvas is
   * stretched by CSS (width: 100%), so without this scale the stroke would
   * drift away from the finger on any screen narrower than 480 px. Falls
   * back to 1:1 when layout is unavailable (e.g. jsdom).
   */
  private posicionEnCanvas(e: PointerEvent): { x: number; y: number } {
    const canvas = this.canvasRef!.nativeElement;
    const rect = canvas.getBoundingClientRect();
    const scaleX = rect.width > 0 ? canvas.width / rect.width : 1;
    const scaleY = rect.height > 0 ? canvas.height / rect.height : 1;
    return { x: (e.clientX - rect.left) * scaleX, y: (e.clientY - rect.top) * scaleY };
  }

  limpiarFirma(): void {
    const canvas = this.canvasRef?.nativeElement;
    if (!this.ctx || !canvas) return;
    this.ctx.clearRect(0, 0, canvas.width, canvas.height);
    this.hasFirma.set(false);
  }

  // --- Acta registration ----------------------------------------------------

  /**
   * Persist the signed warranty acta.
   *
   * Success is only possible when the server answered 2xx with the code it
   * issued; anything else is reported as failure. The button is disabled
   * while the request is in flight because the acta is signed ONCE: a
   * double submission would be a 409 and would tell the client their
   * document failed when the real cause was a double tap.
   */
  registrarActa(): void {
    if (this.guardando() || this.actaRegistrada() || !this.hasFirma() || !this.esFinalizada()) {
      return;
    }

    const firmaDataUrl = this.exportarFirma();
    if (!firmaDataUrl) {
      this.toast.error(
        'No pudimos registrar tu acta',
        'Vuelve a dibujar tu firma e inténtalo de nuevo.',
      );
      return;
    }

    this.guardando.set(true);
    // finalize (not complete): the request failed or succeeded, the CTA must
    // always be usable again. The web resets in complete and stays disabled
    // forever after an error.
    this.otApi
      .firmarActaGarantia(this.otId(), firmaDataUrl)
      .pipe(finalize(() => this.guardando.set(false)))
      .subscribe({
        next: (acta) => {
          // A 2xx without a code proves nothing: the code is what makes the
          // acta verifiable. Missing, it is reported as failure.
          if (!acta?.codigoVerificacion) {
            this.toast.error(
              'No pudimos registrar tu acta',
              'El servidor respondió sin un código de verificación, así que no hay acta que mostrar.',
            );
            return;
          }
          this.acta.set(acta);
          this.toast.success(
            'Acta registrada',
            `Firma y acta guardadas. Tu código de verificación es ${acta.codigoVerificacion}.`,
          );
        },
        error: (err: unknown) => {
          // Failure keeps the drawn signature: the user does not lose their
          // stroke because the server rejected the acta.
          avisarErrorAccion(this.toast, 'No pudimos registrar tu acta', err, MENSAJES_ACTA);
        },
      });
  }

  /**
   * Exports the canvas stroke as a data URL. `toDataURL` on an empty canvas
   * still returns a string (a blank PNG); an empty string means the element
   * is unavailable. Over a tainted canvas it throws SecurityError: a real
   * failure, never reported as success.
   */
  private exportarFirma(): string | null {
    const canvas = this.canvasRef?.nativeElement;
    if (!canvas) return null;
    try {
      const dataUrl = canvas.toDataURL('image/png');
      return dataUrl && dataUrl.length > 0 ? dataUrl : null;
    } catch {
      return null;
    }
  }
}
