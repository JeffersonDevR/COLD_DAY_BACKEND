import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { Subscription, Observable, tap, of } from 'rxjs';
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
  IonToolbar,
  IonRefresher,
} from '@ionic/angular';
import { avisarErrorAccion } from '@core/alertas/mensaje-error';
import { ApiConfig } from '@core/service/api.config';
import { MockDbService } from '@core/service/mock-db.service';
import { ClientesApi } from '@core/service/clientes-api';
import { OtApi } from '@core/service/ot-api';
import { cargarOtDesdeRuta, otDesdeFuente, CargaOtEstado } from '@core/service/ot-carga';
import { pollVisibleTab } from '@core/service/visible-tab-polling';
import { ETIQUETA_ESTADO_OT, tonoEstadoOt } from '@core/service/estado-ot';
import { SseService } from '@core/service/sse.service';
import {
  EstadoOt,
  OtResponse,
  TarifaEstimadaResponse,
  TarifaFuente,
} from '@core/models/common.models';
import { MobileToastService } from '../../core/toast.service';
import { ContenidoRecargaComponent, RecargarDirective } from '../../shared/recargar';

/**
 * A7 — Technical diagnosis and budget (client).
 *
 * Replicates the web contract (diagnostico-ot-page) with two deliberate
 * differences:
 *
 * - The visit tariff is NOT queried on this screen: the visit fee is
 *   disclosed and charged in the OT flow (A6). The visit row shows
 *   "Por confirmar" instead of firing a second estimate.
 * - The chat with the technician is a non-interactive "Próximamente"
 *   banner; the real chat does not exist yet and is not simulated.
 *
 * Everything else is replicated: load with banner + Retry, SSE with a
 * 25 s poll fallback, dictamen with honest fallbacks, fixed three-row
 * breakdown and approve/reject CTAs only in EN_DIAGNOSTICO.
 */
import { ErrorAlertComponent } from '../../shared/ui/error-alert/error-alert';
import { SkeletonComponent } from '../../shared/ui/skeleton/skeleton';
import { ConfirmarComponent } from '../../shared/ui/confirmar/confirmar';

import { etiquetaSaldo, saldoSinVisita } from '../../shared/orden-reglas';
import { DesgloseComponent, DesgloseFila, DesgloseTotal } from '../../shared/ui/desglose/desglose';

@Component({
  selector: 'app-diagnostico',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ConfirmarComponent,
    SkeletonComponent,
    ErrorAlertComponent,
    DesgloseComponent,
    IonRefresher,
    RecargarDirective,
    ContenidoRecargaComponent,
    ReactiveFormsModule,
    IonBackButton,
    IonButton,
    IonButtons,
    IonCard,
    IonCardContent,
    IonContent,
    IonFooter,
    IonHeader,
    IonIcon,
    IonToolbar,
  ],
  templateUrl: './diagnostico.page.html',
})
export class DiagnosticoPage implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly clientesApi = inject(ClientesApi);
  private readonly otApi = inject(OtApi);
  private readonly sse = inject(SseService);
  private readonly apiConfig = inject(ApiConfig);
  private readonly mockDb = inject(MockDbService);
  private readonly toast = inject(MobileToastService);
  private readonly destroyRef = inject(DestroyRef);

  readonly otId = signal('');
  private readonly _otRemoto = signal<OtResponse | undefined>(undefined);

  /** Load state: the failure is ALWAYS visible (with Retry). */
  private cargaOtEstado: CargaOtEstado | null = null;

  /** In mock mode reads the MockDb; against the backend uses the API-loaded OT. */
  readonly ot = otDesdeFuente(this.apiConfig, this.mockDb, this.otId, this._otRemoto);

  /**
   * Visit-tariff estimate. This screen NEVER queries the estimator (the fee
   * is disclosed and charged in the OT flow, A6): it reads the tariff already
   * recorded on the OT (`tarifaVisita`, real backend datum). The signal stays
   * for the web-contract shape; the recorded tariff wins when present.
   */
  readonly estimacion = signal<TarifaEstimadaResponse | null>(null);

  /** Tarifa de visita real: la registrada en la OT (diagnóstico + traslado). */
  readonly tarifaVisita = computed<number | null>(() => {
    const registrada = this.ot()?.tarifaVisita;
    if (registrada != null) return registrada;
    return this.estimacion()?.tarifa ?? null;
  });

  /** Repair budget + recorded visit tariff. */
  readonly saldoSinVisita = saldoSinVisita;
  readonly etiquetaSaldo = etiquetaSaldo;

  /** Lo que se lee antes de aprobar; con la visita pagada, también cuánto falta. */
  readonly textoAprobacion = computed(() => {
    const orden = this.ot();
    const saldo = orden ? saldoSinVisita(orden, this.tarifaVisita()) : null;
    const base = 'El técnico inicia la reparación y ya no podrás cancelar la orden.';
    return saldo == null
      ? base
      : `Ya pagaste la visita: al finalizar pagarás ${this.formatoTotal(saldo)}. ${base}`;
  });

  readonly totalServicio = computed<number>(
    () => (this.ot()?.presupuesto?.total || 0) + (this.tarifaVisita() ?? 0),
  );

  readonly visitaPagada = computed<boolean>(() => this.ot()?.visitaPagada === true);

  /** Lo que el cliente autoriza ahora: el total menos la visita que ya pagó. */
  readonly totalPorAutorizar = computed<number>(
    () => this.totalServicio() - (this.visitaPagada() ? (this.tarifaVisita() ?? 0) : 0),
  );

  /** Technician dictamen with the web fallbacks; null = not loaded yet. */
  readonly dictamen = computed<string | null>(() => {
    const tecnico = this.ot()?.diagnostico;
    return tecnico?.diagnostico || tecnico?.fallaDetectada || null;
  });

  /** Labor: both fields are always set by the mapper; manoDeObra is legacy. */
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

  /** Filas del desglose compartido (la visita ya pagada se marca con un chip). */
  readonly desgloseFilas = computed<DesgloseFila[]>(() => {
    const orden = this.ot();
    const est = this.estimacion();
    const notas: NonNullable<DesgloseFila['notas']> = [];
    if (est) {
      const km = est.distanciaKm.toLocaleString('es-CO');
      notas.push(
        est.fueraDeRango
          ? {
              texto: `Fuera del radio de cobertura (${km} km): se confirma con el técnico`,
              tono: 'aviso',
            }
          : { texto: `Tarifa por distancia: ${km} km · ${this.etiquetaFuente(est.tarifaFuente)}` },
      );
    } else if (this.tarifaVisita() !== null) {
      notas.push({ texto: 'Tarifa por distancia registrada en la orden' });
    } else {
      notas.push({ texto: 'El cargo de visita se confirma con el técnico' });
    }
    const visita: DesgloseFila = {
      nombre: 'Visita: diagnóstico y traslado',
      valor: this.visitaLabel(),
      valorTestId: 'costo-visita',
      visita: true,
      notas,
    };
    if (this.visitaPagada()) {
      visita.estado = { texto: 'Pagada', tono: 'ok' };
      notas.push({ texto: 'No se suma al total a autorizar.', tono: 'ok' });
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
        insumos: orden?.diagnostico?.insumos ?? [],
        insumosTestId: 'insumos-diagnostico',
      },
    ];
  });

  private readonly enDiagnostico = computed(() => this.ot()?.estado === 'EN_DIAGNOSTICO');

  readonly desgloseTotal = computed<DesgloseTotal>(() => ({
    etiqueta: this.enDiagnostico() ? 'Total a autorizar' : 'Total del servicio',
    valor: this.formatoTotal(this.enDiagnostico() ? this.totalPorAutorizar() : this.totalServicio()),
    valorTestId: 'costo-total',
  }));

  private readonly saldoVisible = computed<number | null>(() => {
    const orden = this.ot();
    if (!orden || this.enDiagnostico()) return null;
    return saldoSinVisita(orden, this.tarifaVisita());
  });

  readonly desgloseAbonada = computed(() => {
    const tarifa = this.tarifaVisita();
    return this.saldoVisible() !== null && tarifa !== null
      ? { nombre: 'Visita ya pagada', valor: this.formatoTotal(tarifa) }
      : null;
  });

  readonly desgloseSaldo = computed<DesgloseTotal | null>(() => {
    const orden = this.ot();
    const saldo = this.saldoVisible();
    if (!orden || saldo === null) return null;
    return {
      etiqueta: etiquetaSaldo(orden),
      valor: this.formatoTotal(saldo),
      testId: 'saldo-por-pagar',
    };
  });

  readonly mostrarRechazo = signal(false);
  readonly motivoRechazo = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.minLength(5)],
  });

  /** Header back: returns to the OT (or the panel if no id yet). */
  readonly backHref = computed(() =>
    this.otId() ? `/cliente/ot/${this.otId()}` : '/cliente/panel',
  );

  /** Fallback poll when SSE gives up; `null` while the stream is alive. */
  private suscripcionRespaldo: Subscription | null = null;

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
      // Silent reload (SSE or fallback): on failure keep what the screen
      // is showing; there is no user action to explain.
      error: () => undefined,
    });
  }

  /**
   * Live update: reload the OT when the backend pushes a change for the
   * same order. No toasts: the stream is a silent extra and, if it gives
   * up, the fallback poll takes over.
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
        // En mock el stream llega VACÍO y completa sin error: sin este cierre
        // el poll de respaldo jamás arrancaba y la pantalla nunca refrescaba.
        complete: () => this.iniciarPollDeRespaldo(),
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

  etiquetaFuente(fuente: TarifaFuente): string {
    return fuente === 'ROAD' ? 'Ruta por carretera' : 'Distancia lineal';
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

  readonly confirmandoAprobacion = signal(false);
  readonly aprobando = signal(false);

  aprobarPresupuesto(): void {
    this.confirmandoAprobacion.set(false);
    if (this.aprobando()) return;
    this.aprobando.set(true);
    this.clientesApi.aprobarDiagnostico(this.otId()).subscribe({
      next: () => {
        this.toast.success(
          'Presupuesto aprobado',
          'El técnico ya puede iniciar la reparación del equipo.',
        );
        void this.router.navigate(['/cliente/ot', this.otId()]);
      },
      // No navigation: the approval was not recorded and the user must retry.
      error: (err: unknown) => {
        this.aprobando.set(false);
        avisarErrorAccion(this.toast, 'No se pudo aprobar el presupuesto', err);
      },
    });
  }

  abrirRechazo(): void {
    this.motivoRechazo.setValue('');
    this.motivoRechazo.markAsUntouched();
    this.mostrarRechazo.set(true);
  }

  cerrarRechazo(): void {
    this.mostrarRechazo.set(false);
  }

  rechazarPresupuesto(): void {
    if (this.motivoRechazo.invalid) return;

    this.clientesApi.rechazarDiagnostico(this.otId(), this.motivoRechazo.value).subscribe({
      next: () => {
        this.mostrarRechazo.set(false);
        this.toast.warning(
          'Presupuesto rechazado',
          'Se abrió un caso de mediación administrativa.',
        );
        void this.router.navigate(['/cliente/ot', this.otId()]);
      },
      // The panel stays open with the reason intact so the user can retry.
      error: (err: unknown) =>
        avisarErrorAccion(this.toast, 'No se pudo rechazar el presupuesto', err),
    });
  }

  /** Reject-form feedback without repeating the copy on the button. */
  ayudaMotivo(): string | null {
    if (this.motivoRechazo.pristine || !this.motivoRechazo.invalid) return null;
    return 'El motivo debe tener al menos 5 caracteres.';
  }
}
