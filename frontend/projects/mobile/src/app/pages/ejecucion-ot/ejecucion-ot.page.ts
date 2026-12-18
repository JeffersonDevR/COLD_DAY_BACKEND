import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  OnInit,
  computed,
  effect,
  inject,
  signal,
  untracked,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  FormArray,
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { Router } from '@angular/router';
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
  IonInput,
  IonSpinner,
  IonTextarea,
  IonToolbar,
  IonRefresher,
} from '@ionic/angular';
import { Subscription, Observable, tap, forkJoin, of, catchError, finalize } from 'rxjs';
import { ApiHttpError } from '@core/alertas/api-http.error';
import { avisarErrorAccion, mensajeErrorAccion } from '@core/alertas/mensaje-error';
import { ApiConfig } from '@core/service/api.config';
import { MockDbService } from '@core/service/mock-db.service';
import { SseService } from '@core/service/sse.service';
import { TecnicoPresenciaService } from '@core/service/tecnico-presencia.service';
import { TecnicoTrackingService } from '@core/service/tecnico-tracking.service';
import { RutaSeguimientoService } from '@core/service/ruta-seguimiento.service';
import { TecnicosApi } from '@core/service/tecnicos-api';
import { CargaOtEstado, cargarOtDesdeRuta, otDesdeFuente } from '@core/service/ot-carga';
import { OtApi } from '@core/service/ot-api';
import { PagoIniciadoDto, PagosApi, TipoPago } from '@core/service/pagos-api';
import { pollVisibleTab } from '@core/service/visible-tab-polling';
import { ETIQUETA_ESTADO_OT, tonoEstadoOt } from '@core/service/estado-ot';
import {
  EstadoOt,
  MedioPago,
  OtResponse,
  SolicitudInsumoResponse,
} from '@core/models/common.models';
import { MobileToastService } from '../../core/toast.service';
import { CatalogoInsumosService, ProductoCatalogo } from '../../core/catalogo-insumos';
import { ActivatedRoute } from '@angular/router';
import { ContenidoRecargaComponent, RecargarDirective } from '../../shared/recargar';
import { etiquetaTotal, saldoSinVisita, totalConVisita } from '../../shared/orden-reglas';

/** Only a 409 proves the client has not paid yet or the order moved elsewhere. */
const MENSAJES_DESPLAZAMIENTO: Record<number, string> = {
  409: 'No se pudo iniciar el desplazamiento: el cliente puede no haber pagado la visita todavía, o la orden cambió de estado en otro dispositivo. Actualiza e intenta de nuevo.',
};

const INTERVALO_PEDIDOS_MS = 30_000;
const ESTADOS_PEDIDO_EN_CURSO: readonly string[] = ['SOLICITADO', 'ASIGNADO', 'DESPACHADO'];

/** B3 — Technician execution: travel, arrival, diagnosis and closure. */
import { ErrorAlertComponent } from '../../shared/ui/error-alert/error-alert';
import { SkeletonComponent } from '../../shared/ui/skeleton/skeleton';
import { ConfirmarComponent } from '../../shared/ui/confirmar/confirmar';
import { MapaSeguimientoComponent } from '../seguimiento-ot/mapa-seguimiento.component';

@Component({
  selector: 'app-ejecucion-ot',
  changeDetection: ChangeDetectionStrategy.OnPush,
  // Una ruta por pantalla: su petición muere con la página.
  providers: [RutaSeguimientoService],
  imports: [
    MapaSeguimientoComponent,
    ConfirmarComponent,
    SkeletonComponent,
    ErrorAlertComponent,
    IonRefresher,
    RecargarDirective,
    ContenidoRecargaComponent,
    IonFooter,
    ReactiveFormsModule,
    IonBackButton,
    IonButton,
    IonButtons,
    IonCard,
    IonCardContent,
    IonContent,
    IonHeader,
    IonIcon,
    IonInput,
    IonSpinner,
    IonTextarea,
    IonToolbar,
  ],
  templateUrl: './ejecucion-ot.page.html',
})
export class EjecucionOtPage implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly otApi = inject(OtApi);
  private readonly tecnicosApi = inject(TecnicosApi);
  private readonly pagosApi = inject(PagosApi);
  private readonly presencia = inject(TecnicoPresenciaService);
  private readonly tracking = inject(TecnicoTrackingService);
  private readonly rutaSeguimiento = inject(RutaSeguimientoService);
  private readonly sse = inject(SseService);
  private readonly apiConfig = inject(ApiConfig);
  private readonly mockDb = inject(MockDbService);
  private readonly toast = inject(MobileToastService);
  private readonly catalogo = inject(CatalogoInsumosService);
  private readonly destroyRef = inject(DestroyRef);

  readonly otId = signal('');
  private readonly _otRemoto = signal<OtResponse | undefined>(undefined);
  private cargaOtEstado: CargaOtEstado | null = null;
  private suscripcionRespaldo: Subscription | null = null;

  readonly ot = otDesdeFuente(this.apiConfig, this.mockDb, this.otId, this._otRemoto);

  readonly enSitio = signal(false);
  /** Evita que un doble toque envíe dos veces el mismo paso. */
  readonly enviandoPaso = signal(false);
  readonly enviandoDiagnostico = signal(false);
  readonly finalizando = signal(false);
  readonly insumosOt = signal<SolicitudInsumoResponse[]>([]);
  private readonly pagos = signal<readonly PagoIniciadoDto[]>([]);
  /** Reloj de la pantalla: sin él el aviso de ETA vencido no aparecería solo. */
  private readonly ahora = signal(Date.now());
  /** Pedidos en los que el técnico eligió seguir esperando (solo en esta pantalla). */
  readonly avisosPlegados = signal<ReadonlySet<string>>(new Set());
  readonly confirmandoCambio = signal<string | null>(null);
  readonly cambiandoProveedor = signal<string | null>(null);
  readonly confirmandoCierre = signal(false);

  readonly etiquetaTotal = etiquetaTotal;
  readonly totalConVisita = totalConVisita;
  readonly saldoSinVisita = saldoSinVisita;
  readonly visitaPagada = computed(() => this.ot()?.visitaPagada === true);
  readonly desplazamientoBloqueadoPorPago = computed(
    () => this.ot()?.estado === 'ASIGNADA' && this.ot()?.visitaPagada === false,
  );
  /**
   * El presupuesto ya se mandó y el cliente todavía no responde: la OT sigue en
   * `EN_DIAGNOSTICO` hasta que apruebe (o cancele si lo rechaza), así que el
   * estado solo no alcanza para saber si falta enviar algo.
   */
  readonly presupuestoEnviado = computed(() => {
    const orden = this.ot();
    return orden?.estado === 'EN_DIAGNOSTICO' && !!orden.presupuesto;
  });
  /** El paso en el que va la orden: lo primero que se lee. */
  /** Mapa hacia el domicilio, solo mientras el técnico va en camino. */
  readonly comoLlegar = computed<string | null>(() => {
    const orden = this.ot();
    if (!orden || orden.llegadaEn || (orden.estado !== 'ASIGNADA' && orden.estado !== 'EN_CAMINO')) {
      return null;
    }
    const destino = orden.punto
      ? `${orden.punto.latitud},${orden.punto.longitud}`
      : orden.direccion;
    return destino
      ? `https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(destino)}`
      : null;
  });

  /**
   * Tu posición, la misma que ve el cliente: la publica el reporte de ubicación
   * mientras la orden está en movimiento. Sin GPS no se inventa nada.
   */
  readonly miPosicion = this.tracking.ultimaPosicion.asReadonly();
  readonly rutaCodificada = this.rutaSeguimiento.rutaCodificada.asReadonly();

  /** El mapa con la ruta solo mientras vas hacia el domicilio y hay punto del cliente. */
  readonly mostrarRuta = computed(() => this.comoLlegar() !== null && !!this.ot()?.punto);

  readonly paso = computed(() => {
    const orden = this.ot();
    switch (orden?.estado) {
      case 'ASIGNADA':
        return this.desplazamientoBloqueadoPorPago() ? 'Visita pendiente de pago' : 'Lista para salir';
      case 'EN_CAMINO':
        return this.enSitio() ? 'Diagnóstico' : 'En camino';
      case 'EN_DIAGNOSTICO':
        return this.presupuestoEnviado() ? 'Esperando al cliente' : 'Diagnóstico';
      case 'FINALIZADA':
        return 'Servicio finalizado';
      case undefined:
        return '';
      default:
        return ETIQUETA_ESTADO_OT[orden!.estado];
    }
  });

  /** Recorrido completo de la orden, para saber dónde va y qué falta. */
  readonly pasosOt = ['Asignada', 'En camino', 'Diagnóstico', 'Reparación', 'Finalizada'] as const;

  /** Índice del paso actual en `pasosOt`; -1 si la orden salió del recorrido (p. ej. cancelada). */
  readonly pasoActual = computed<number>(() => {
    switch (this.ot()?.estado) {
      case 'ASIGNADA':
        return 0;
      case 'EN_CAMINO':
        return this.enSitio() ? 2 : 1;
      case 'EN_DIAGNOSTICO':
        return 2;
      case 'EN_REPARACION':
        return 3;
      case 'FINALIZADA':
        return 4;
      default:
        return -1;
    }
  });

  /** Una sola acción en el pie, la del paso. */
  readonly accionPie = computed<'salir' | 'llegar' | 'diagnostico' | 'finalizar' | 'volver' | null>(
    () => {
      const estado = this.ot()?.estado;
      if (estado === 'ASIGNADA') return 'salir';
      if (estado === 'EN_CAMINO' && !this.enSitio()) return 'llegar';
      if (this.mostrarDiagnostico()) return 'diagnostico';
      if (estado === 'EN_REPARACION') return 'finalizar';
      return estado === 'FINALIZADA' ? 'volver' : null;
    },
  );

  /** Visita estimada mientras la orden no la tenga registrada (se fija al cerrar). */
  private readonly visitaEstimada = signal<number | null>(null);
  private readonly visita = computed(() => this.ot()?.tarifaVisita ?? this.visitaEstimada());

  /** `true` cuando el total mostrado ya incluye la visita. */
  readonly incluyeVisita = computed(() => this.visita() !== null);

  /** Presupuesto más visita; sin presupuesto no se afirma un valor. */
  readonly valorACobrar = computed<number | null>(() => {
    const orden = this.ot();
    if (!orden?.presupuesto) return null;
    return orden.presupuesto.total + (this.visita() ?? 0);
  });

  /** Lo que el cliente ya pagó por la visita: no se le vuelve a cobrar. */
  readonly visitaAbonada = computed(() => (this.ot()?.visitaPagada ? (this.visita() ?? 0) : 0));

  /** Lo que el técnico todavía debe recibir del cliente al cerrar. */
  readonly saldoPorCobrar = computed(() => (this.valorACobrar() ?? 0) - this.visitaAbonada());

  /** El cliente ya pagó el saldo en línea: no hay nada que cobrar ni que consignar. */
  readonly saldoEnLinea = computed(() => this.pagadoEnLinea('SALDO'));

  /**
   * Comisión por consignar: 15 % de lo que el técnico recibe directamente. Lo pagado en
   * línea ya lo tiene la plataforma (la calcula y registra el servidor).
   */
  readonly comision = computed(() => {
    const visitaEnLinea = this.pagadoEnLinea('VISITA') ? (this.visita() ?? 0) : 0;
    return Math.round(((this.valorACobrar() ?? 0) - visitaEnLinea) * 0.15);
  });

  /** La misma tarifa que usa el servidor al cerrar, pedida al llegar al cierre. */
  private estimarVisita(): void {
    const orden = this.ot();
    const punto = orden?.punto;
    if (orden?.estado !== 'EN_REPARACION' || orden.tarifaVisita != null || !punto) return;
    this.otApi.estimarTarifa(punto).subscribe({
      next: (estimacion) =>
        this.visitaEstimada.set(estimacion.fueraDeRango ? null : estimacion.tarifa),
      error: () => this.visitaEstimada.set(null),
    });
  }

  readonly mostrarDiagnostico = computed(() => {
    const estado = this.ot()?.estado;
    if (this.presupuestoEnviado()) return false;
    return estado === 'EN_DIAGNOSTICO' || (estado === 'EN_CAMINO' && this.enSitio());
  });

  readonly diagnosticoForm = new FormGroup({
    diagnostico: new FormControl('', {
      nonNullable: true,
      validators: [Validators.required],
    }),
    manoDeObra: new FormControl<number | null>(null, {
      validators: [Validators.required, Validators.min(0)],
    }),
  });

  /** Los repuestos esperan el precio de los proveedores: el cliente aún no puede aprobar. */
  readonly repuestosPendientes = computed(() => this.ot()?.presupuesto?.repuestosPendientes === true);
  readonly completandoPresupuesto = signal(false);

  readonly insumos = new FormArray<FormGroup>([]);

  /** Búsqueda rápida en el catálogo (mock aprobado hasta que exista el endpoint). */
  readonly busquedaInsumo = signal('');
  readonly resultadosCatalogo = computed<ProductoCatalogo[]>(() =>
    this.catalogo.buscar(this.busquedaInsumo(), this.ot()?.categoriaServicio),
  );
  readonly busquedaActiva = computed(() => this.busquedaInsumo().trim().length >= 2);

  /** Intento de envío: hace visibles los campos faltantes (antes el botón
   * fallaba en silencio y parecía muerto). */
  readonly intentoEnvio = signal(false);
  readonly formularioIncompleto = computed(() => {
    if (!this.intentoEnvio()) return false;
    return this.diagnosticoForm.invalid || this.insumos.invalid;
  });

  /**
   * Valor vivo del formulario: los FormGroup no son signals, así que sin este
   * espejo el total computado nunca se invalidaba al escribir (medido en el
   * walkthrough: el presupuesto no reaccionaba).
   */
  private readonly valorDiagnostico = signal(this.diagnosticoForm.getRawValue());

  readonly manoDeObraViva = computed<number>(() => this.valorDiagnostico().manoDeObra ?? 0);
  /** Los repuestos ya no los escribe el técnico: los suma el precio del proveedor. */
  readonly totalPresupuesto = computed<number>(() => this.manoDeObraViva());

  constructor() {
    this.diagnosticoForm.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.valorDiagnostico.set(this.diagnosticoForm.getRawValue()));
    effect(() => this.presencia.sincronizarOt(this.ot()));
    // La ruta por calles se pide con la misma guarda de costo que el seguimiento
    // del cliente (60 s o 200 m); sin posición o sin punto queda la recta o nada.
    effect(() => {
      const origen = this.miPosicion();
      const orden = this.ot();
      if (!this.mostrarRuta()) return;
      untracked(() =>
        this.rutaSeguimiento.actualizar(origen, orden?.punto ?? null, {
          visible: typeof document === 'undefined' || document.visibilityState === 'visible',
          estado: orden?.estado,
        }),
      );
    });
    inject(DestroyRef).onDestroy(() => this.rutaSeguimiento.detener());
    // Solo cuando cambia la orden o su estado: no en cada recarga del mismo punto.
    const claveCierre = computed(() => {
      const orden = this.ot();
      return orden?.estado === 'EN_REPARACION' ? orden.id : null;
    });
    effect(() => {
      if (!claveCierre()) return;
      untracked(() => {
        this.estimarVisita();
        this.cargarPagos();
      });
    });
  }

  /** Deslizar: orden e insumos; el formulario no se toca. */
  readonly recargar = (): Observable<unknown> => {
    // Con la carga inicial fallida, deslizar es reintentar: así se quita el aviso.
    if (this.otErrorCarga()) {
      this.reintentarCargaOt();
      return of(null);
    }
    return forkJoin([
      this.otApi.getOtById(this.otId()),
      // Como en la carga inicial: sin insumos la orden se actualiza igual.
      this.tecnicosApi.getInsumosOt(this.otId()).pipe(catchError(() => of(this.insumosOt()))),
    ]).pipe(
      tap(([orden, insumos]) => {
        this._otRemoto.set(orden);
        this.ahora.set(Date.now());
        this.insumosOt.set(insumos);
        this.cargarPagos();
      }),
    );
  };

  ngOnInit(): void {
    // Aparte del respaldo del SSE: los cambios de un pedido no llegan por el stream de la OT.
    pollVisibleTab(INTERVALO_PEDIDOS_MS)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.ahora.set(Date.now());
        if (this.insumosOt().some((pedido) => ESTADOS_PEDIDO_EN_CURSO.includes(pedido.estado))) {
          this.cargarInsumos();
        }
      });
    this.cargaOtEstado = cargarOtDesdeRuta(
      this.route,
      this.otApi,
      (id) => {
        this.otId.set(id);
        this.escucharCambiosDeEstado(id);
        this.cargarInsumos();
      },
      (orden) => this._otRemoto.set(orden),
    );
  }

  otErrorCarga(): string | null {
    return this.cargaOtEstado?.error() ?? null;
  }

  reintentarCargaOt(): void {
    this.cargaOtEstado?.reintentar();
  }

  cargandoInicial(): boolean {
    return !this.ot() && !this.otErrorCarga();
  }

  private recargarOt(): void {
    this.otApi.getOtById(this.otId()).subscribe({
      next: (orden) => {
        this._otRemoto.set(orden);
        this.cargarPagos();
      },
      error: () => undefined,
    });
  }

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

  private iniciarPollDeRespaldo(): void {
    if (this.suscripcionRespaldo) return;
    this.suscripcionRespaldo = pollVisibleTab()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.recargarOt());
  }

  /** Pagos en línea de la orden, al cierre; si falla se conserva lo que ya se sabía. */
  private cargarPagos(): void {
    if (this.ot()?.estado !== 'EN_REPARACION') return;
    this.pagosApi.listarPorOt(this.otId()).subscribe({
      next: (pagos) => this.pagos.set(pagos),
      error: () => undefined,
    });
  }

  private pagadoEnLinea(tipo: TipoPago): boolean {
    return this.pagos().some((pago) => pago.tipo === tipo && pago.estado === 'APROBADO');
  }

  private cargarInsumos(): void {
    this.tecnicosApi.getInsumosOt(this.otId()).subscribe({
      next: (insumos) => {
        this.ahora.set(Date.now());
        this.insumosOt.set(insumos);
      },
      error: () => undefined,
    });
  }

  /** Aceptado, sin despachar y con el tiempo prometido ya cumplido. El servidor lo vuelve a validar. */
  etaVencido(pedido: SolicitudInsumoResponse): boolean {
    const estadoOt = this.ot()?.estado;
    return (
      estadoOt !== 'FINALIZADA' &&
      estadoOt !== 'CANCELADA' &&
      pedido.estado === 'ASIGNADO' &&
      !!pedido.etaMinutos &&
      !!pedido.aceptadaEn &&
      this.ahora() >= Date.parse(pedido.aceptadaEn) + pedido.etaMinutos * 60_000
    );
  }

  minutosTranscurridos(pedido: SolicitudInsumoResponse): number {
    return pedido.aceptadaEn ? Math.floor((this.ahora() - Date.parse(pedido.aceptadaEn)) / 60_000) : 0;
  }

  seguirEsperando(pedido: SolicitudInsumoResponse): void {
    this.confirmandoCambio.set(null);
    this.avisosPlegados.update((plegados) => new Set(plegados).add(pedido.id));
  }

  cambiarProveedor(pedido: SolicitudInsumoResponse): void {
    if (this.cambiandoProveedor()) return;
    this.cambiandoProveedor.set(pedido.id);
    this.tecnicosApi.cambiarProveedorInsumo(pedido.id).subscribe({
      next: () => {
        // Es el mismo pedido con otro proveedor: su aviso empieza completo.
        this.avisosPlegados.update((plegados) => new Set([...plegados].filter((id) => id !== pedido.id)));
        this.terminarCambio();
        void this.toast.success(
          'Buscando otro proveedor',
          'El pedido se ofreció de nuevo a los proveedores cercanos.',
        );
      },
      error: (err: unknown) => {
        this.terminarCambio();
        // En un 409 el servidor dice por qué (ya despachó, o todavía no vence).
        const motivo =
          err instanceof ApiHttpError && err.status === 409 ? err.message : mensajeErrorAccion(err);
        void this.toast.error('No se pudo cambiar de proveedor', motivo);
      },
    });
  }

  private terminarCambio(): void {
    this.cambiandoProveedor.set(null);
    this.confirmandoCambio.set(null);
    this.cargarInsumos();
  }

  iniciarDesplazamiento(): void {
    if (this.desplazamientoBloqueadoPorPago()) {
      void this.toast.info(
        'Visita pendiente de pago',
        'El cliente debe pagar la visita antes de que puedas iniciar el desplazamiento.',
      );
      return;
    }
    if (this.enviandoPaso()) return;
    this.enviandoPaso.set(true);
    this.tecnicosApi.iniciarDesplazamiento(this.otId()).pipe(finalize(() => this.enviandoPaso.set(false))).subscribe({
      next: () => {
        void this.toast.info('En camino', 'El cliente puede rastrear tu trayecto en vivo.');
        this.recargarOt();
      },
      error: (err: Error) =>
        void avisarErrorAccion(
          this.toast,
          'No se pudo iniciar el desplazamiento',
          err,
          MENSAJES_DESPLAZAMIENTO,
        ),
    });
  }

  llegarADomicilio(): void {
    if (this.enviandoPaso()) return;
    this.enviandoPaso.set(true);
    this.tecnicosApi.llegarADomicilio(this.otId()).pipe(finalize(() => this.enviandoPaso.set(false))).subscribe({
      next: () => {
        this.enSitio.set(true);
        this.recargarOt();
        void this.toast.success('Llegada registrada', 'Registra el diagnóstico y el presupuesto.');
      },
      error: (err: Error) =>
        void avisarErrorAccion(this.toast, 'No se pudo registrar la llegada', err),
    });
  }

  agregarInsumo(): void {
    this.insumos.push(
      new FormGroup({
        descripcion: new FormControl('', { nonNullable: true, validators: [Validators.required] }),
        cantidad: new FormControl(1, {
          nonNullable: true,
          validators: [Validators.required, Validators.min(1)],
        }),
      }),
    );
  }

  quitarInsumo(index: number): void {
    this.insumos.removeAt(index);
  }

  buscarInsumo(valor: unknown): void {
    this.busquedaInsumo.set(typeof valor === 'string' ? valor : '');
  }

  /** Agrega la línea del catálogo con cantidad 1; el técnico ajusta después. */
  agregarDesdeCatalogo(producto: ProductoCatalogo): void {
    this.insumos.push(
      new FormGroup({
        descripcion: new FormControl(producto.nombre, {
          nonNullable: true,
          validators: [Validators.required],
        }),
        cantidad: new FormControl(1, {
          nonNullable: true,
          validators: [Validators.required, Validators.min(1)],
        }),
      }),
    );
    this.busquedaInsumo.set('');
  }

  enviarDiagnostico(): void {
    if (this.diagnosticoForm.invalid || this.insumos.invalid) {
      // El fallo nunca es silencioso: se marcan los campos y se explica qué falta.
      this.intentoEnvio.set(true);
      this.diagnosticoForm.markAllAsTouched();
      this.insumos.controls.forEach((grupo) => grupo.markAllAsTouched());
      void this.toast.warning(
        'Faltan datos del diagnóstico',
        'Completa el diagnóstico, la mano de obra y cada insumo con su cantidad antes de enviar.',
      );
      return;
    }
    if (this.enviandoDiagnostico()) return;
    this.intentoEnvio.set(false);

    const valor = this.diagnosticoForm.getRawValue();
    const insumos = this.insumos.controls.map((grupo) => {
      const linea = grupo.getRawValue() as { descripcion: string; cantidad: number };
      return { descripcion: linea.descripcion.trim(), cantidad: linea.cantidad };
    });

    this.enviandoDiagnostico.set(true);
    this.tecnicosApi
      .registrarDiagnostico(this.otId(), {
        diagnostico: valor.diagnostico.trim(),
        manoDeObra: valor.manoDeObra ?? undefined,
        insumos,
        // Con insumos, los repuestos se suman cuando los proveedores coticen.
        presupuestoDiferido: true,
      })
      .subscribe({
        next: () => {
          this.enviandoDiagnostico.set(false);
          this.insumos.clear();
          this.diagnosticoForm.reset();
          this.recargarOt();
          void this.toast.success(
            'Presupuesto notificado',
            'El cliente recibió la cotización para su aprobación.',
          );
        },
        error: (err: Error) => {
          this.enviandoDiagnostico.set(false);
          void avisarErrorAccion(this.toast, 'No se pudo enviar el diagnóstico', err);
        },
      });
  }

  /** Suma al presupuesto los precios de los proveedores y lo libera al cliente. */
  completarPresupuesto(): void {
    if (this.completandoPresupuesto()) return;
    this.completandoPresupuesto.set(true);
    this.tecnicosApi.completarPresupuesto(this.otId(), 0).subscribe({
      next: () => {
        this.completandoPresupuesto.set(false);
        this.recargarOt();
        void this.toast.success('Presupuesto completo', 'El cliente ya puede aprobarlo con los repuestos.');
      },
      error: (err: Error) => {
        this.completandoPresupuesto.set(false);
        void avisarErrorAccion(this.toast, 'Aún falta el precio de un proveedor', err);
      },
    });
  }

  finalizarServicio(medio: MedioPago): void {
    const consigna = this.valorACobrar() !== null && !this.saldoEnLinea();
    this.confirmandoCierre.set(false);
    if (this.finalizando()) return;
    this.finalizando.set(true);
    this.tecnicosApi.finalizarServicio(this.otId(), medio).subscribe({
      next: () => {
        this.finalizando.set(false);
        this.presencia.liberarContexto();
        this.recargarOt();
        void this.toast.success(
          'Servicio finalizado',
          consigna
            ? 'Consigna la comisión en Gestión para volver a recibir órdenes.'
            : 'El cliente ya puede firmar el acta.',
        );
      },
      error: (err: Error) => {
        this.finalizando.set(false);
        void avisarErrorAccion(this.toast, 'No se pudo finalizar el servicio', err);
      },
    });
  }

  irAlPanel(): void {
    void this.router.navigate(['/tecnico/ots']);
  }

  etiquetaEstado(estado: EstadoOt): string {
    return ETIQUETA_ESTADO_OT[estado];
  }

  tonoEstado(estado: EstadoOt): string {
    return tonoEstadoOt(estado);
  }

  etiquetaInsumo(estado: string): string {
    switch (estado) {
      case 'SOLICITADO':
        return 'Solicitado';
      case 'ASIGNADO':
        return 'Asignado';
      case 'DESPACHADO':
        return 'Despachado';
      case 'ENTREGADO':
        return 'Entregado';
      case 'SIN_PROVEEDOR':
        return 'Sin proveedor';
      default:
        return estado;
    }
  }
}
