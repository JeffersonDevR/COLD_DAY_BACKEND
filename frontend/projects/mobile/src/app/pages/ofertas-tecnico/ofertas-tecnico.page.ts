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
import { Router } from '@angular/router';
import {
  IonButton,
  IonHeader,
  IonIcon,
  IonSelect,
  IonSelectOption,
  IonSpinner,
  IonToolbar,
  IonRefresher,
} from '@ionic/angular';
import { ApiHttpError } from '@core/alertas/api-http.error';
import { avisarErrorAccion } from '@core/alertas/mensaje-error';
import { AUXILIARES_MAX } from '@core/environment/auxiliares';
import {
  CategoriaServicio,
  OfertaTecnicoResponse,
  TecnicoResponse,
} from '@core/models/common.models';
import { SseService } from '@core/service/sse.service';
import { mensajeErrorGeolocation } from '@core/service/geolocation.service';
import { TecnicoPresenciaService } from '@core/service/tecnico-presencia.service';
import { TecnicosApi } from '@core/service/tecnicos-api';
import { OtApi } from '@core/service/ot-api';
import { cargarTecnicoAutenticado } from '@core/service/tecnico-sesion';
import { pollVisibleTab } from '@core/service/visible-tab-polling';
import { categoriaLabel } from '@core/ui/labels';
import { iconoCategoria as iconoDeCategoria } from '../../core/icono-categoria';
import { MobileGeolocationService } from '../../core/geolocation-native';
import { MobileToastService } from '../../core/toast.service';
import { EmptyStateComponent } from '../../shared/ui/empty-state/empty-state';
import { ErrorAlertComponent } from '../../shared/ui/error-alert/error-alert';
import { MarcaBarraComponent } from '../../shared/ui/marca-barra/marca-barra';
import { SkeletonComponent } from '../../shared/ui/skeleton/skeleton';
import { ConfirmarComponent } from '../../shared/ui/confirmar/confirmar';
import { PageComponent } from '../../shared/ui/page/page';
import { UrgenciaOferta, VigenciaOfertas, urgenciaOferta } from './oferta-urgencia';
import { Observable, catchError, tap, switchMap, of, throwError } from 'rxjs';
import { ContenidoRecargaComponent, RecargarDirective } from '../../shared/recargar';

/** Only a 409 proves another technician took the order first. */
const MENSAJES_ACEPTAR_OFERTA: Record<number, string> = {
  409: 'Esta orden ya la tomó otro técnico.',
};

/** B1 — Offer radar for the technician (broadcast, first to accept wins). */
@Component({
  selector: 'app-ofertas-tecnico',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    ConfirmarComponent,
    IonRefresher,
    RecargarDirective,
    ContenidoRecargaComponent,
    PageComponent,
    IonButton,
    IonHeader,
    IonIcon,
    IonSelect,
    IonSelectOption,
    IonSpinner,
    IonToolbar,
    SkeletonComponent,
    ErrorAlertComponent,
    EmptyStateComponent,
    MarcaBarraComponent,
  ],
  templateUrl: './ofertas-tecnico.page.html',
})
export class OfertasTecnicoPage implements OnInit {
  private readonly tecnicosApi = inject(TecnicosApi);
  private readonly otApi = inject(OtApi);
  private readonly toast = inject(MobileToastService);
  private readonly router = inject(Router);
  private readonly sse = inject(SseService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly presencia = inject(TecnicoPresenciaService);
  private readonly geolocation = inject(MobileGeolocationService);

  readonly tecnico = signal<TecnicoResponse | undefined>(undefined);
  readonly ofertas = signal<OfertaTecnicoResponse[]>([]);
  readonly cargando = signal(true);
  readonly errorCarga = signal(false);
  readonly loadingOt = signal<string | null>(null);
  readonly activandoUbicacion = signal(false);

  /** Sin reporte de ubicación el backend no te incluye en ninguna oferta: se avisa aquí. */
  readonly ubicacionApagada = computed(() => this.presencia.modo() === 'apagada');
  readonly ubicacionMotivo = computed(() => this.presencia.motivo());

  /** Auxiliares por OT; 0 = aceptar sin ayudantes. */
  private readonly auxiliaresPorOt = signal<Record<string, number>>({});

  /** Oferta que espera confirmación antes de aceptarse. */
  readonly porConfirmar = signal<OfertaTecnicoResponse | null>(null);

  /** Tarifa de visita estimada por OT; sin estimación no se muestra valor. */
  private readonly visitas = signal<Record<string, number>>({});
  private readonly visitasPedidas = new Set<string>();

  readonly auxiliaresMax = AUXILIARES_MAX;
  readonly auxiliaresOpciones = Array.from({ length: AUXILIARES_MAX + 1 }, (_, i) => i);

  /** Etiqueta canónica de la categoría: mismo vocabulario que la web (labels.ts). */
  readonly categoriaLabel = categoriaLabel;

  readonly validacionAprobada = computed(() => this.tecnico()?.estadoValidacion === 'APROBADO');
  readonly bloqueadoPorLiquidacion = computed(
    () => this.tecnico()?.estadoOperativo === 'BLOQUEADO_POR_LIQUIDACION',
  );

  /**
   * Pide el permiso del sistema (en nativo) y recién entonces enciende el
   * reporte: sin permiso el watch del WebView falla en silencio.
   */
  activarUbicacion(): void {
    if (this.activandoUbicacion()) return;
    this.activandoUbicacion.set(true);
    this.geolocation.obtenerPosicion().subscribe({
      next: () => {
        this.activandoUbicacion.set(false);
        this.presencia.activar();
        void this.toast.info(
          'Ubicación activada',
          'Ya puedes recibir ofertas de clientes cerca de ti.',
        );
      },
      error: (err: unknown) => {
        this.activandoUbicacion.set(false);
        void this.toast.error('No pudimos activar tu ubicación', mensajeErrorGeolocation(err));
      },
    });
  }

  reintentarUbicacion(): void {
    this.presencia.reintentar();
  }

  /** Deslizar: sin perfil cargado lo pide primero; si falla, conserva lo visible. */
  readonly recargar = (): Observable<unknown> => {
    const ofertasDe = (id: string) =>
      this.tecnicosApi.getOfertasParaTecnico(id).pipe(
        tap((ofertas) => {
          this.errorCarga.set(false);
          this.mostrar(ofertas);
        }),
      );
    // El bloqueo por liquidación sale del perfil: deslizar siempre lo trae de nuevo
    // (la consignación puede haberse aprobado sola mientras tanto). Si el perfil
    // falla pero ya había uno, se usa ese y las ofertas igual se actualizan.
    const anterior = this.tecnico();
    return this.tecnicosApi.getMiPerfil().pipe(
      catchError((err: unknown) => (anterior ? of(anterior) : throwError(() => err))),
      tap((perfil) => this.tecnico.set(perfil ?? anterior)),
      switchMap(() => {
        const actual = this.tecnico();
        return actual ? ofertasDe(actual.id) : of(null);
      }),
    );
  };

  ngOnInit(): void {
    this.cargarPerfil();

    this.escucharOfertas();

    pollVisibleTab()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.refrescarPerfil();
        this.cargarOfertas(false);
      });
  }

  /** Ionic conserva la pestaña: al volver a ella (p. ej. desde Gestión) el bloqueo se revisa ya. */
  ionViewWillEnter(): void {
    if (this.tecnico()) this.refrescarPerfil();
  }

  /**
   * La pantalla vive mientras la app está abierta: sin esto, «Operación bloqueada»
   * quedaba en pantalla aunque la consignación ya estuviera aprobada.
   */
  private refrescarPerfil(): void {
    cargarTecnicoAutenticado(this.tecnicosApi, (tecnico) => {
      // Con error llega `undefined`: se conserva el perfil que ya se ve.
      if (tecnico) this.tecnico.set(tecnico);
    });
  }

  /** Sin perfil no hay radar: el fallo se dice, no se confunde con «sin ofertas». */
  private cargarPerfil(): void {
    this.cargando.set(true);
    cargarTecnicoAutenticado(
      this.tecnicosApi,
      (tecnico) => {
        this.tecnico.set(tecnico);
        if (tecnico) {
          this.cargarOfertas(true);
        } else {
          this.cargando.set(false);
        }
      },
      () => {
        this.cargando.set(false);
        this.errorCarga.set(true);
      },
    );
  }

  private cargarOfertas(inicial: boolean): void {
    const tecnico = this.tecnico();
    if (!tecnico) {
      this.cargando.set(false);
      return;
    }
    if (inicial) this.cargando.set(true);
    this.tecnicosApi.getOfertasParaTecnico(tecnico.id).subscribe({
      next: (ofertas) => {
        this.errorCarga.set(false);
        this.cargando.set(false);
        this.mostrar(ofertas);
      },
      error: () => {
        this.cargando.set(false);
        if (!inicial) return;
        this.errorCarga.set(true);
      },
    });
  }

  private mostrar(ofertas: OfertaTecnicoResponse[]): void {
    this.vigencia.registrar(ofertas);
    this.ofertas.set(ofertas);
    for (const oferta of ofertas) this.estimarVisita(oferta);
  }

  /** Una consulta por oferta; si falla se vuelve a intentar en la siguiente carga. */
  private estimarVisita(oferta: OfertaTecnicoResponse): void {
    const { id, punto } = oferta.ot;
    if (punto?.latitud == null || punto.longitud == null || this.visitasPedidas.has(id)) return;
    this.visitasPedidas.add(id);
    this.otApi.estimarTarifa(punto).subscribe({
      next: ({ tarifa, fueraDeRango }) => {
        if (!fueraDeRango && tarifa != null) {
          this.visitas.update((mapa) => ({ ...mapa, [id]: tarifa }));
        }
      },
      error: () => this.visitasPedidas.delete(id),
    });
  }

  /** La barra de vencimiento se mide contra el primer valor visto de cada oferta. */
  private readonly vigencia = new VigenciaOfertas();

  urgencia(oferta: OfertaTecnicoResponse): UrgenciaOferta {
    return urgenciaOferta(oferta.segundosRestantes);
  }

  porcentajeTiempo(oferta: OfertaTecnicoResponse): number {
    return this.vigencia.porcentaje(oferta);
  }

  visitaDe(otId: string): string | null {
    const tarifa = this.visitas()[otId];
    return tarifa == null ? null : `Visita estimada: $ ${tarifa.toLocaleString('es-CO')} COP`;
  }

  resumenOferta(oferta: OfertaTecnicoResponse): string {
    const visita = this.visitaDe(oferta.ot.id);
    return [
      `${categoriaLabel(oferta.ot.categoriaServicio)} en ${oferta.ot.direccion}`,
      `Auxiliares: ${this.auxiliaresDe(oferta.ot.id)}`,
      ...(visita ? [visita] : []),
    ].join('. ') + '.';
  }

  reintentar(): void {
    this.errorCarga.set(false);
    if (this.tecnico()) {
      this.cargarOfertas(true);
    } else {
      this.cargarPerfil();
    }
  }

  private escucharOfertas(): void {
    this.sse
      .abrirOfertasTecnico()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: () => {
          void this.toast.info(
            'Nueva oferta',
            'Hay una nueva orden de trabajo disponible cerca de ti.',
          );
          this.cargarOfertas(false);
        },
        error: () => undefined,
      });
  }

  auxiliaresDe(otId: string): number {
    return this.auxiliaresPorOt()[otId] ?? 0;
  }

  setAuxiliares(otId: string, valor: number): void {
    const numero = Number(valor);
    this.auxiliaresPorOt.update((mapa) => ({
      ...mapa,
      [otId]: Number.isInteger(numero) && numero >= 0 ? numero : 0,
    }));
  }

  aceptar(oferta: OfertaTecnicoResponse): void {
    this.porConfirmar.set(null);
    const tecnico = this.tecnico();
    if (!tecnico) {
      void this.toast.error('Error', 'No encontramos tu perfil de técnico.');
      return;
    }
    if (!this.validacionAprobada()) {
      void this.toast.error(
        'Cuenta no habilitada',
        'Tu documentación todavía no está aprobada: no puedes tomar servicios.',
      );
      return;
    }
    if (this.bloqueadoPorLiquidacion()) {
      void this.toast.error(
        'Operación bloqueada',
        'Debes legalizar tus liquidaciones pendientes para tomar servicios.',
      );
      return;
    }

    const auxiliares = this.auxiliaresDe(oferta.ot.id);
    if (!Number.isInteger(auxiliares) || auxiliares < 0 || auxiliares > AUXILIARES_MAX) {
      void this.toast.error(
        'Auxiliares inválidos',
        `Indica un número entero entre 0 y ${AUXILIARES_MAX}. Usa 0 si no necesitas ayudantes.`,
      );
      return;
    }

    this.loadingOt.set(oferta.ot.id);
    this.tecnicosApi.aceptarOferta(oferta.id, tecnico.id, auxiliares).subscribe({
      next: () => {
        this.loadingOt.set(null);
        const detalle = auxiliares > 0 ? ` con ${auxiliares} auxiliar(es)` : '';
        void this.toast.success(
          '¡Servicio asignado!',
          `Tomaste la orden ${oferta.ot.codigo || 'sin código'}${detalle}. Desplázate al domicilio.`,
        );
        // B3 (ejecución) ya existe: se abre directo en la OT tomada.
        void this.router.navigate(['/tecnico/ejecucion', oferta.ot.id]);
      },
      error: (err: Error) => {
        this.loadingOt.set(null);
        const concurrencia = err instanceof ApiHttpError && err.status === 409;
        void avisarErrorAccion(
          this.toast,
          concurrencia ? 'Error de concurrencia' : 'No se pudo tomar la orden',
          err,
          MENSAJES_ACEPTAR_OFERTA,
        );
      },
    });
  }

  distancia(km: number): string {
    return `${km.toLocaleString('es-CO', { maximumFractionDigits: 1 })} km`;
  }

  /**
   * `distanciaKm` llega en 0 mientras el backend no exponga la distancia real
   * (ver aOfertaTecnico). Mostrar "0 km" sería inventar una métrica: en ese
   * caso el chip solo afirma «Dentro de tu radio».
   */
  distanciaValor(oferta: OfertaTecnicoResponse): string | null {
    return oferta.distanciaKm > 0 ? this.distancia(oferta.distanciaKm) : null;
  }

  irAPanel(): void {
    void this.router.navigate(['/tecnico/ots']);
  }

  expira(segundos: number): string {
    const total = Math.max(0, Math.floor(segundos));
    const minutos = Math.floor(total / 60);
    const resto = total % 60;
    return minutos > 0 ? `${minutos}m ${resto}s` : `${resto}s`;
  }

  /** Icono decorativo de la categoría de la oferta; no lleva dato, por eso el
   * contenedor va con aria-hidden en la plantilla. */
  iconoCategoria(categoria: CategoriaServicio): string {
    return iconoDeCategoria(categoria);
  }

  trackOt(_: number, oferta: OfertaTecnicoResponse): string {
    return oferta.id;
  }
}
