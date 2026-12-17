import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  HostListener,
  OnDestroy,
  OnInit,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';
import { A11yModule } from '@angular/cdk/a11y';
import { catchError, interval, of, startWith, switchMap, Subscription, Observable, tap } from 'rxjs';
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
import { categoriaLabel } from '@core/ui/labels';
import { ApiConfig } from '@core/service/api.config';
import { MockDbService } from '@core/service/mock-db.service';
import { ClientesApi } from '@core/service/clientes-api';
import { PagosApi } from '@core/service/pagos-api';
import { OtApi } from '@core/service/ot-api';
import { cargarOtDesdeRuta, otDesdeFuente, CargaOtEstado } from '@core/service/ot-carga';
import { rutaLocal } from '@core/service/distancia-local';
import { pollVisibleTab, tabVisible } from '@core/service/visible-tab-polling';
import {
  ESTADOS_TECNICO_EN_MOVIMIENTO,
  RutaSeguimientoService,
} from '@core/service/ruta-seguimiento.service';
import { ETIQUETA_ESTADO_OT, tonoEstadoOt } from '@core/service/estado-ot';
import { SseService } from '@core/service/sse.service';
import { enlaceSoporte } from '../../shared/soporte';
import { SolicitudDraftService } from '@core/service/solicitud-draft.service';
import { EstadoOt, OtResponse, Point } from '@core/models/common.models';
import { MobileToastService } from '../../core/toast.service';
import {
  AccionOt,
  accionOtCliente,
  etiquetaTotal,
  puedePagarVisita,
  totalConVisita,
  saldoSinVisita,
  etiquetaSaldo,
} from '../../shared/orden-reglas';
import { MapaSeguimientoComponent } from './mapa-seguimiento.component';
import { OtTimelineComponent } from './ot-timeline.component';
import { ContenidoRecargaComponent, RecargarDirective } from '../../shared/recargar';

/** Lo que la pantalla dice en grande; `estado` es la etiqueta de la orden. */
type DatoDominante =
  | { tipo: 'buscando' }
  | { tipo: 'en-camino'; etaMin: number | null; distanciaKm: number | null }
  | { tipo: 'llegada'; llegadaEn: string }
  | { tipo: 'estado' };

/**
 * A6 — Seguimiento de la orden de trabajo (cliente).
 *
 * La web es la fuente del comportamiento; acá se porta el mismo contrato con
 * dos diferencias deliberadas:
 *
 * - Sin radar: con SOLICITADA/BUSCANDO_TECNICO el dato dominante dice
 *   "Buscando técnico"; no se piden técnicos cercanos ni se dibuja mapa.
 * - Sin estimación de tarifa embebida en la OT: el monto de la visita se pide a
 *   POST /api/ot/tarifa/estimar (valor real, nunca un hardcode) solo cuando el
 *   panel de pago aplica. Si falla o está fuera de rango no se pinta monto.
 *
 * Todo lo demás se replica: carga con banner + Reintentar, SSE con fallback a
 * poll de 25 s, sondeo de posición de 15 s solo con la app visible (404 = sin
 * posición todavía; otros errores conservan el último punto), ruta por calles
 * con guarda de costo (60 s / 200 m) vía `RutaSeguimientoService`, distancia y
 * ETA locales (haversine, 25 km/h), pago de visita, cancelación y disputa con
 * modal, y CTAs de Acta/Calificar solo en FINALIZADA.
 */
import { ErrorAlertComponent } from '../../shared/ui/error-alert/error-alert';
import { SkeletonComponent } from '../../shared/ui/skeleton/skeleton';
import { ConfirmarComponent } from '../../shared/ui/confirmar/confirmar';

@Component({
  selector: 'app-seguimiento-ot',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ConfirmarComponent,
    SkeletonComponent,
    ErrorAlertComponent,
    IonRefresher,
    RecargarDirective,
    ContenidoRecargaComponent,
    DatePipe,
    DecimalPipe,
    ReactiveFormsModule,
    A11yModule,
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
    MapaSeguimientoComponent,
    OtTimelineComponent,
  ],
  // Page-scoped: el guarda de costo arranca limpio en cada visita y muere con la pantalla.
  providers: [RutaSeguimientoService],
  templateUrl: './seguimiento-ot.page.html',
})
export class SeguimientoOtPage implements OnInit, OnDestroy {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly draftService = inject(SolicitudDraftService);
  private readonly clientesApi = inject(ClientesApi);
  private readonly pagosApi = inject(PagosApi);
  private readonly otApi = inject(OtApi);
  private readonly sse = inject(SseService);
  private readonly apiConfig = inject(ApiConfig);
  private readonly mockDb = inject(MockDbService);
  private readonly toast = inject(MobileToastService);
  private readonly destroyRef = inject(DestroyRef);
  /** Guarda de costo de la ruta por calles (no se pide en cada tick de 15 s). */
  private readonly rutaSeguimiento = inject(RutaSeguimientoService);

  readonly otId = signal('');
  private readonly _otRemoto = signal<OtResponse | undefined>(undefined);

  /** Estado de la carga: el fallo SIEMPRE se ve (con Reintentar). */
  private cargaOtEstado: CargaOtEstado | null = null;

  /** En mock lee del MockDb; contra el backend usa la OT cargada por API. */
  readonly ot = otDesdeFuente(this.apiConfig, this.mockDb, this.otId, this._otRemoto);

  readonly tecnicoUbicacion = signal<Point | null>(null);
  /** Geometría real por calles; `null` → el mapa dibuja la recta. */
  readonly rutaCodificada = this.rutaSeguimiento.rutaCodificada.asReadonly();
  readonly distanciaKm = signal<number | null>(null);
  readonly etaMin = signal<number | null>(null);

  /** Sondeo de la posición del técnico; `null` cuando no aplica. */
  private suscripcionSeguimiento: Subscription | null = null;

  /** Poll de respaldo cuando SSE se rinde; `null` mientras el stream está vivo. */
  private suscripcionRespaldo: Subscription | null = null;

  /** Con técnico asignado y en movimiento tiene sentido hablar de mapa y cargo. */
  readonly mostrarSeguimientoActivo = computed<boolean>(() => {
    const orden = this.ot();
    if (!orden?.tecnicoId) return false;
    return ESTADOS_TECNICO_EN_MOVIMIENTO.includes(orden.estado);
  });

  readonly mostrarModalCancelar = signal(false);
  readonly motivoControl = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.minLength(5)],
  });
  readonly mostrarModalDisputa = signal(false);
  readonly motivoDisputaControl = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.minLength(5)],
  });

  /** RF-F1-26: medio de pago de la visita y estado de la petición. */
  readonly confirmandoVisita = signal(false);
  readonly pagandoVisita = signal(false);

  /**
   * El pago de la visita aplica cuando la OT quedó CANCELADA/DISPUTADA
   * (presupuesto rechazado; en móvil el backend real responde CANCELADA) y
   * también mientras está ASIGNADA sin pago (WS5): el técnico no puede iniciar
   * el desplazamiento hasta que el cobro quede registrado.
   */
  readonly puedePagarVisita = computed<boolean>(() => {
    const orden = this.ot();
    return !!orden && puedePagarVisita(orden);
  });

  /**
   * Pagar una CANCELADA/DISPUTADA reabre el despacho; pagar una ASIGNADA solo
   * habilita el desplazamiento. Gobierna el copy del panel.
   */
  readonly pagoVisitaReabreDespacho = computed<boolean>(() => {
    const estado = this.ot()?.estado;
    return estado === 'CANCELADA' || estado === 'DISPUTADA';
  });

  /** La única acción rellena de la pantalla, en el pie; `null` = no hay pie. */
  readonly accionPrincipal = computed<AccionOt>(() => {
    const orden = this.ot();
    return orden ? accionOtCliente(orden) : null;
  });

  /**
   * "En camino" solo con la OT en EN_CAMINO: una ASIGNADA puede estar esperando
   * el pago de la visita y el técnico todavía no se mueve.
   */
  readonly datoDominante = computed<DatoDominante | null>(() => {
    const orden = this.ot();
    if (!orden) return null;
    if (orden.estado === 'SOLICITADA' || orden.estado === 'BUSCANDO_TECNICO') {
      return { tipo: 'buscando' };
    }
    // Desde el diagnóstico la llegada es noticia vieja: se dice el estado.
    if (orden.llegadaEn && (orden.estado === 'ASIGNADA' || orden.estado === 'EN_CAMINO')) {
      return { tipo: 'llegada', llegadaEn: orden.llegadaEn };
    }
    if (orden.estado === 'EN_CAMINO' && orden.tecnicoId) {
      return { tipo: 'en-camino', etaMin: this.etaMin(), distanciaKm: this.distanciaKm() };
    }
    return { tipo: 'estado' };
  });

  /** Reloj de la pantalla: mueve el «buscando hace N min» sin recargar. */
  private readonly ahora = signal(Date.now());

  /** Minutos desde que se creó la orden mientras se busca técnico; `null` sin fecha. */
  readonly minutosBuscando = computed<number | null>(() => {
    const creada = this.ot()?.fechaCreacion;
    if (!creada) return null;
    const inicio = new Date(creada).getTime();
    if (Number.isNaN(inicio)) return null;
    return Math.max(0, Math.floor((this.ahora() - inicio) / 60_000));
  });

  /** «Llevamos N min/h/días»: en minutos una búsqueda larga se vuelve ilegible. */
  readonly textoBuscando = computed<string | null>(() => {
    const min = this.minutosBuscando();
    if (min === null) return null;
    if (min < 1) return 'Empezamos hace menos de 1 min';
    if (min < 60) return `Llevamos ${min} min`;
    if (min < 1440) return `Llevamos ${Math.floor(min / 60)} h`;
    const dias = Math.floor(min / 1440);
    return `Llevamos ${dias} ${dias === 1 ? 'día' : 'días'}`;
  });

  /** Tarifa real de la visita (POST /api/ot/tarifa/estimar); `null` = no se pinta. */
  readonly tarifaVisita = signal<number | null>(null);

  /** Clave estable del destino: no relanza la estimación en cada refresco de la OT. */
  private readonly destinoVisita = computed<string | null>(() => {
    const punto = this.puedePagarVisita() ? this.ot()?.punto : null;
    return punto ? `${punto.latitud},${punto.longitud}` : null;
  });

  readonly categoriaLabel = categoriaLabel;
  readonly etiquetaTotal = etiquetaTotal;
  readonly totalConVisita = totalConVisita;
  readonly saldoSinVisita = saldoSinVisita;
  readonly enlaceSoporte = enlaceSoporte;
  readonly etiquetaSaldo = etiquetaSaldo;

  /** `$ 50.000 COP` en es-CO (misma convención que A7). */
  formatoCop(valor: number): string {
    return `$ ${valor.toLocaleString('es-CO')} COP`;
  }

  constructor() {
    interval(30_000)
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.ahora.set(Date.now()));
    effect((onCleanup) => {
      const clave = this.destinoVisita();
      this.tarifaVisita.set(null);
      if (!clave) return;
      const [latitud, longitud] = clave.split(',').map(Number);
      const suscripcion = this.otApi.estimarTarifa({ latitud, longitud }).subscribe({
        next: (estimacion) =>
          this.tarifaVisita.set(
            estimacion.fueraDeRango || estimacion.tarifa === null ? null : estimacion.tarifa,
          ),
        error: () => this.tarifaVisita.set(null),
      });
      onCleanup(() => suscripcion.unsubscribe());
    });
  }

  /** Deslizar: trae la orden de nuevo y reevalúa el sondeo del técnico. */
  readonly recargar = (): Observable<unknown> => {
    // Con la carga inicial fallida, deslizar es reintentar: así se quita el aviso.
    if (this.otErrorCarga()) {
      this.reintentarCargaOt();
      return of(null);
    }
    return this.otApi.getOtById(this.otId()).pipe(
      tap((orden) => {
        this._otRemoto.set(orden);
        this.iniciarSeguimientoTecnico(this.otId());
        this.recalcularDistancia();
      }),
    );
  };

  ngOnInit(): void {
    this.cargaOtEstado = cargarOtDesdeRuta(
      this.route,
      this.otApi,
      (id) => {
        this.otId.set(id);
        this.iniciarSeguimientoTecnico(id);
        this.escucharCambiosDeEstado(id);
      },
      (orden) => {
        this._otRemoto.set(orden);
        // La orden llegó después del id: reevalúa si el sondeo aplica.
        this.iniciarSeguimientoTecnico(this.otId());
        this.recalcularDistancia();
      },
    );
  }

  /** Copy del fallo de la carga; null mientras no haya fallo. */
  otErrorCarga(): string | null {
    return this.cargaOtEstado?.error() ?? null;
  }

  /** `true` mientras no hay OT ni error que mostrar (carga inicial en curso). */
  cargandoInicial(): boolean {
    return !this.ot() && !this.otErrorCarga();
  }

  reintentarCargaOt(): void {
    this.cargaOtEstado?.reintentar();
  }

  private recargarOt(): void {
    this.otApi.getOtById(this.otId()).subscribe({
      next: (orden) => {
        this._otRemoto.set(orden);
        // El estado pudo cambiar (p. ej. una disputa saca a la OT del
        // seguimiento): reevalúa el sondeo con la orden recién cargada.
        this.iniciarSeguimientoTecnico(this.otId());
        this.recalcularDistancia();
      },
      // Recarga silenciosa (SSE o respaldo): si falla se conserva lo que la
      // pantalla está mostrando; no hay acción del usuario que explicar.
      error: () => undefined,
    });
  }

  /**
   * Actualización en vivo: el backend empuja cada cambio de estado por SSE y
   * se recarga la OT. Es solo una mejora: si el stream se rinde (mock, red
   * caída, reintentos agotados) arranca el poll de respaldo y la página sigue.
   */
  private escucharCambiosDeEstado(id: string): void {
    this.sse
      .abrirOtStream(id)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (payload) => {
          // Solo reacciona al cambio de la orden que se está viendo.
          if (payload.otId !== this.otId()) return;
          this.anunciarMomentoDeLaOrden(payload.destino, payload.visitaPagadaEn);
          this.recargarOt();
        },
        error: () => {
          // El stream es un extra: nunca rompe ni alerta. Si se rinde, el
          // poll de respaldo toma la posta.
          this.iniciarPollDeRespaldo();
        },
        // En mock el stream llega VACÍO y completa sin error: sin este cierre
        // el poll de respaldo jamás arrancaba y la pantalla nunca refrescaba.
        complete: () => this.iniciarPollDeRespaldo(),
      });
  }

  /**
   * Anuncia los momentos que llegan SOLOS, en `info` para no confundirlos con
   * la confirmación de una acción propia. La llegada NO se avisa: la tarjeta
   * del técnico ya lo muestra.
   */
  private anunciarMomentoDeLaOrden(destino: EstadoOt, visitaPagadaEn?: string): void {
    // El pago de la visita no cambia el estado: llega como ASIGNADA con
    // `visitaPagadaEn`. Es la confirmación de Wompi (webhook), no una asignación.
    if (destino === 'ASIGNADA' && visitaPagadaEn) {
      this.toast.success('Visita pagada', 'El técnico ya puede iniciar el desplazamiento.');
      return;
    }
    if (destino === 'ASIGNADA') {
      this.toast.info(
        'Técnico asignado',
        'Un técnico aceptó tu orden de trabajo. Puedes seguir su avance en esta pantalla.',
      );
      return;
    }
    if (destino === 'EN_DIAGNOSTICO') {
      this.toast.info(
        'Presupuesto recibido',
        'El técnico envió el presupuesto de la reparación. Revísalo y apruébalo para continuar.',
      );
    }
  }

  /**
   * Plan B del stream: refresca la OT cada 25 s (solo con la app visible).
   * Idempotente, muere con el componente y nunca corre mientras SSE está vivo.
   */
  private iniciarPollDeRespaldo(): void {
    if (this.suscripcionRespaldo) return;
    this.suscripcionRespaldo = pollVisibleTab()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.recargarOt());
  }

  /** Sondea la posición del técnico asignado y recalcula distancia/ETA. */
  private iniciarSeguimientoTecnico(id: string): void {
    // La OT se carga de forma asíncrona: se invoca al entrar el id y otra vez
    // cuando llega la orden; es idempotente y reacciona a los dos órdenes.
    const debe = this.mostrarSeguimientoActivo();
    if (!debe) {
      // Sin técnico en movimiento el endpoint responde 404: se conserva la
      // última posición conocida y no se sondea.
      this.detenerSeguimientoTecnico();
      return;
    }
    if (this.suscripcionSeguimiento) return;

    // El sondeo solo corre con la app visible: en segundo plano cada tick era
    // una petición gastada (y batería).
    this.suscripcionSeguimiento = pollVisibleTab(15000)
      .pipe(
        startWith(0),
        switchMap(() =>
          this.otApi.getTecnicoUbicacion(id).pipe(
            // Un fallo real (sesión vencida, 5xx, sin red) NO es "sin posición"
            // (404 llega como `null`): se conserva el último punto y el sondeo
            // sigue vivo en vez de cortarse para siempre.
            catchError(() => of(this.tecnicoUbicacion())),
          ),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((ubicacion) => {
        this.tecnicoUbicacion.set(ubicacion);
        this.recalcularDistancia();
        // La ruta por calles se pide acá, pero el guarda decide si se gasta.
        this.actualizarRuta();
      });
  }

  private detenerSeguimientoTecnico(): void {
    this.suscripcionSeguimiento?.unsubscribe();
    this.suscripcionSeguimiento = null;
  }

  /**
   * Pide la ruta real por calles al guarda de costo. Nunca muestra error: un
   * fallo (404/502/503) llega como `null` y el mapa se queda con la recta.
   */
  private actualizarRuta(): void {
    const origen = this.tecnicoUbicacion();
    const destino = this.ot()?.punto;
    if (!origen || !destino) return;
    this.rutaSeguimiento.actualizar(origen, destino, {
      visible: tabVisible(),
      estado: this.ot()?.estado,
    });
  }

  ngOnDestroy(): void {
    // Ninguna petición de ruta sobrevive a la pantalla.
    this.rutaSeguimiento.detener();
  }

  /**
   * Distancia y ETA en el navegador (haversine, 25 km/h). El poll de 15 s NO
   * puede pedir la distancia a Mapbox en cada tick: quemaba cuota.
   */
  private recalcularDistancia(): void {
    const origen = this.tecnicoUbicacion();
    const destino = this.ot()?.punto;
    if (!origen || !destino) {
      this.distanciaKm.set(null);
      this.etaMin.set(null);
      return;
    }
    const ruta = rutaLocal(origen, destino);
    this.distanciaKm.set(ruta.distanciaKm);
    this.etaMin.set(ruta.duracionMin);
  }

  puedeCancelar(): boolean {
    const estado = this.ot()?.estado;
    return (
      estado === 'SOLICITADA' ||
      estado === 'BUSCANDO_TECNICO' ||
      estado === 'ASIGNADA' ||
      estado === 'EN_CAMINO' ||
      estado === 'EN_DIAGNOSTICO'
    );
  }

  etiquetaEstado(estado: EstadoOt): string {
    return ETIQUETA_ESTADO_OT[estado];
  }

  tonoEstado(estado: EstadoOt): 'ok' | 'curso' | 'espera' | 'cerrada' {
    return tonoEstadoOt(estado);
  }

  /** Sin técnicos es definitivo: se parte de una solicitud nueva ya diligenciada. */
  solicitarDeNuevo(orden: OtResponse): void {
    this.draftService.guardar({
      categoria: orden.categoriaServicio,
      descripcion: orden.descripcionFalla,
      direccion: orden.direccion ?? '',
      coordenadas: orden.punto ?? null,
      evidenciaUrl: '',
      actualizadoEn: new Date().toISOString(),
    });
    this.irA(['/cliente/solicitar']);
  }

  irA(ruta: string[]): void {
    void this.router.navigateByUrl(ruta.join('/'));
  }

  confirmarCancelacion(): void {
    if (this.motivoControl.invalid) return;

    const motivo = this.motivoControl.value;
    this.clientesApi.cancelarOt(this.otId(), motivo).subscribe({
      next: () => {
        this.mostrarModalCancelar.set(false);
        this.toast.warning(
          'Servicio cancelado',
          'La orden de trabajo quedó cancelada.',
        );
        void this.router.navigateByUrl('/cliente/panel');
      },
      // El modal queda abierto con el motivo escrito para que reintente.
      error: (err: unknown) => {
        avisarErrorAccion(this.toast, 'No se pudo cancelar el servicio', err);
      },
    });
  }

  confirmarDisputa(): void {
    if (this.motivoDisputaControl.invalid) return;

    this.clientesApi.abrirDisputa(this.otId(), this.motivoDisputaControl.value).subscribe({
      next: () => {
        this.mostrarModalDisputa.set(false);
        this.toast.warning('Disputa abierta', 'Un administrador revisará tu caso.');
        this.recargarOt();
      },
      error: (err: unknown) => avisarErrorAccion(this.toast, 'No se pudo abrir la disputa', err),
    });
  }

  /**
   * RF-F1-26: inicia el cobro de la visita en Wompi y abre su checkout. La
   * visita solo queda pagada cuando el webhook de Wompi la aprueba; ese aviso
   * llega por SSE (`visitaPagadaEn`).
   */
  pagarVisita(): void {
    this.confirmandoVisita.set(false);
    const tarifa = this.tarifaVisita();
    if (this.pagandoVisita() || !tarifa) return;

    this.pagandoVisita.set(true);
    this.pagosApi
      .iniciarPago({
        otId: this.otId(),
        tipo: 'VISITA',
        monto: tarifa,
        idempotencyKey: `mob-${this.otId()}-VISITA-${Date.now()}`,
        urlRetorno: typeof window !== 'undefined' ? window.location.href : undefined,
      })
      .subscribe({
        next: (pago) => {
          this.pagandoVisita.set(false);
          if (pago.checkoutUrl && typeof window !== 'undefined') {
            window.open(pago.checkoutUrl, '_blank', 'noopener,noreferrer');
            this.toast.info('Completa el pago en Wompi', 'Te avisamos aquí cuando se confirme.');
          }
        },
        error: (err: unknown) => {
          this.pagandoVisita.set(false);
          avisarErrorAccion(this.toast, 'No se pudo iniciar el pago', err);
        },
      });
  }

  /** Abre el modal de cancelación con el motivo limpio. */
  abrirModalCancelar(): void {
    this.motivoControl.setValue('');
    this.motivoControl.markAsUntouched();
    this.mostrarModalCancelar.set(true);
  }

  /** Abre el modal de disputa con el motivo limpio. */
  abrirModalDisputa(): void {
    this.motivoDisputaControl.setValue('');
    this.motivoDisputaControl.markAsUntouched();
    this.mostrarModalDisputa.set(true);
  }

  /** Escape cierra el modal abierto: el foco lo devuelve focus-trap del CDK. */
  @HostListener('document:keydown.escape')
  protected cerrarModalConEscape(): void {
    if (this.mostrarModalCancelar()) this.mostrarModalCancelar.set(false);
    if (this.mostrarModalDisputa()) this.mostrarModalDisputa.set(false);
  }

  /** Feedback de los formularios modales sin repetir el copy en cada botón. */
  ayudaMotivo(control: FormControl<string>): string | null {
    if (control.pristine || !control.invalid) return null;
    return 'El motivo debe tener al menos 5 caracteres.';
  }
}
