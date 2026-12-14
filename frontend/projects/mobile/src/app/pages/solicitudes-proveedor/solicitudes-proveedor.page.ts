import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import {
  IonButton,
  IonHeader,
  IonInput,
  IonSpinner,
  IonToolbar,
  IonRefresher,
} from '@ionic/angular';
import { ApiHttpError } from '@core/alertas/api-http.error';
import { mensajeErrorAccion } from '@core/alertas/mensaje-error';
import {
  EstadoRequerimiento,
  OfertaInsumoEstado,
  OfertaInsumoResponse,
  ProveedorResponse,
} from '@core/models/common.models';
import { mensajeErrorGeolocation } from '@core/service/geolocation.service';
import { ProveedoresApi } from '@core/service/proveedores-api';
import { MobileGeolocationService } from '../../core/geolocation-native';
import { MobileToastService } from '../../core/toast.service';
import { EmptyStateComponent } from '../../shared/ui/empty-state/empty-state';
import { ErrorAlertComponent } from '../../shared/ui/error-alert/error-alert';
import { PageComponent } from '../../shared/ui/page/page';
import { MarcaBarraComponent } from '../../shared/ui/marca-barra/marca-barra';
import { SkeletonComponent } from '../../shared/ui/skeleton/skeleton';
import { Observable, tap, forkJoin, catchError, of } from 'rxjs';
import { ContenidoRecargaComponent, RecargarDirective } from '../../shared/recargar';

/** Tope del ETA que el proveedor puede comprometer (el backend lo valida igual). */
const ETA_MAXIMO_MINUTOS = 240;
/** Mensaje del servidor cuando el técnico le quitó el pedido a este proveedor. */
const PEDIDO_REEMPLAZADO = 'Este pedido ya no es tuyo';

/** C1 — Provider portal: insumos requests with accept (with ETA) / reject / dispatch / deliver. */
@Component({
  selector: 'app-solicitudes-proveedor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    IonRefresher,
    RecargarDirective,
    ContenidoRecargaComponent,
    IonButton,
      IonHeader,
    IonInput,
  IonSpinner,
    IonToolbar,
    SkeletonComponent,
    ErrorAlertComponent,
    EmptyStateComponent,
    MarcaBarraComponent,
    PageComponent,
  ],
  templateUrl: './solicitudes-proveedor.page.html',
})
export class SolicitudesProveedorPage implements OnInit {
  private readonly proveedoresApi = inject(ProveedoresApi);
  private readonly toast = inject(MobileToastService);
  private readonly geolocation = inject(MobileGeolocationService);

  readonly ofertas = signal<OfertaInsumoResponse[]>([]);
  readonly cargando = signal(true);
  readonly errorCarga = signal(false);
  /** 403 means the documentary gate blocks the provider, not a network failure. */
  readonly validacionBloquea = signal(false);
  readonly accionEnCurso = signal<string | null>(null);

  /** Perfil propio: de ahí sale si ya fijó dónde opera. */
  readonly perfil = signal<ProveedorResponse | null>(null);
  readonly fijandoUbicacion = signal(false);
  /** Sin ubicación fijada no le llegan solicitudes: el aviso se reparte por radio. */
  readonly sinUbicacion = computed(() => {
    const perfil = this.perfil();
    return perfil !== null && (perfil.latitud == null || perfil.longitud == null);
  });
  /** Compuerta: sin ubicación no se gestiona la bandeja, salvo que haya un pedido
   aceptado sin entregar, que no puede quedar atrapado detrás del aviso. */
  readonly bloqueadoPorUbicacion = computed(
    () =>
      this.sinUbicacion() &&
      !this.ofertas().some(
        (oferta) => oferta.estado === 'ACEPTADA' && oferta.requerimiento?.estado !== 'ENTREGADO',
      ),
  );

  /** Oferta que se está aceptando: el proveedor primero compromete sus minutos. */
  readonly ofertaAceptando = signal<string | null>(null);
  readonly etaTexto = signal('');
  /** Atajos de ETA en minutos; "Otro" habilita escribir un valor propio. */
  readonly etaRapidos = [15, 30, 45, 60] as const;
  readonly etaOtro = signal(false);
  readonly etaValido = computed(() => {
    const texto = this.etaTexto().trim();
    const minutos = Number(texto);
    return texto !== '' && Number.isInteger(minutos) && minutos >= 1 && minutos <= ETA_MAXIMO_MINUTOS;
  });

  /** Precio total que cobra el proveedor por los repuestos (COP). */
  readonly precioTexto = signal('');
  readonly precioValido = computed(() => {
    const texto = this.precioTexto().trim();
    const precio = Number(texto);
    return texto !== '' && Number.isFinite(precio) && precio > 0;
  });

  readonly conteoTexto = computed(() => {
    const n = this.solicitudesPorGestionar();
    if (n === 0 || this.bloqueadoPorUbicacion()) return null;
    return n === 1 ? '1 solicitud por gestionar' : `${n} solicitudes por gestionar`;
  });

  /** Pendientes (por decidir) + aceptadas (por entregar): lo que se gestiona.
   Rechazadas/expiradas/canceladas ya están resueltas y no cuentan. */
  readonly solicitudesPorGestionar = computed(
    () =>
      this.ofertas().filter(
        (oferta) => oferta.estado === 'PENDIENTE' || oferta.estado === 'ACEPTADA',
      ).length,
  );

  /** Deslizar: solo cambia los datos si llegan las solicitudes. */
  readonly recargar = (): Observable<unknown> =>
    forkJoin([
      this.proveedoresApi.getMisSolicitudes(),
      this.proveedoresApi.getMiPerfil().pipe(catchError(() => of(null))),
    ]).pipe(
      tap(([ofertas, perfil]) => {
        this.ofertas.set(ofertas);
        if (perfil) this.perfil.set(perfil);
        this.errorCarga.set(false);
        this.validacionBloquea.set(false);
      }),
    );

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    // Solo alimenta el aviso de ubicación: si falla, la pantalla funciona igual.
    this.proveedoresApi.getMiPerfil().subscribe({
      next: (perfil) => this.perfil.set(perfil),
      error: () => this.perfil.set(null),
    });
    this.cargando.set(true);
    this.errorCarga.set(false);
    this.validacionBloquea.set(false);
    this.proveedoresApi.getMisSolicitudes().subscribe({
      next: (ofertas) => {
        this.ofertas.set(ofertas);
        this.cargando.set(false);
      },
      error: (err) => {
        this.errorCarga.set(true);
        this.validacionBloquea.set(err instanceof ApiHttpError && err.status === 403);
        this.cargando.set(false);
      },
    });
  }

  /** Pide el permiso del sistema (en nativo) y guarda la posición actual como lugar de operación. */
  fijarUbicacion(): void {
    if (this.fijandoUbicacion()) return;
    this.fijandoUbicacion.set(true);
    this.geolocation.obtenerPosicion().subscribe({
      next: (posicion) => {
        this.proveedoresApi.fijarMiUbicacion(posicion.latitud, posicion.longitud).subscribe({
          next: (perfil) => {
            this.fijandoUbicacion.set(false);
            this.perfil.set(perfil);
            void this.toast.success('Ubicación guardada', 'Ya te llegan las solicitudes cercanas a tu zona.');
          },
          error: (err: unknown) => {
            this.fijandoUbicacion.set(false);
            void this.toast.error('No pudimos guardar tu ubicación', mensajeErrorAccion(err));
          },
        });
      },
      error: (err: unknown) => {
        this.fijandoUbicacion.set(false);
        void this.toast.error('No pudimos obtener tu ubicación', mensajeErrorGeolocation(err));
      },
    });
  }

  /** Abre el compromiso de ETA, precargado con el que se sugiere por la distancia. */
  abrirAceptar(oferta: OfertaInsumoResponse): void {
    this.ofertaAceptando.set(oferta.id);
    const sugerido = oferta.etaSugeridoMinutos;
    this.etaTexto.set(sugerido == null ? '' : String(sugerido));
    this.etaOtro.set(sugerido != null && !(this.etaRapidos as readonly number[]).includes(sugerido));
  }

  elegirEta(minutos: number): void {
    this.etaOtro.set(false);
    this.etaTexto.set(String(minutos));
  }

  elegirOtroEta(): void {
    this.etaOtro.set(true);
    if ((this.etaRapidos as readonly number[]).includes(Number(this.etaTexto()))) this.etaTexto.set('');
  }

  cancelarAceptar(): void {
    this.ofertaAceptando.set(null);
    this.etaTexto.set('');
    this.etaOtro.set(false);
    this.precioTexto.set('');
  }

  onEta(evento: Event): void {
    const valor = (evento as CustomEvent<{ value?: string | number | null }>).detail?.value;
    this.etaTexto.set(valor == null ? '' : String(valor));
  }

  onPrecio(evento: Event): void {
    const valor = (evento as CustomEvent<{ value?: string | number | null }>).detail?.value;
    this.precioTexto.set(valor == null ? '' : String(valor));
  }

  confirmarAceptar(oferta: OfertaInsumoResponse): void {
    if (!this.etaValido() || !this.precioValido()) return;
    this.aceptar(oferta, Number(this.etaTexto()), Number(this.precioTexto()));
  }

  aceptar(oferta: OfertaInsumoResponse, etaMinutos: number, precio: number): void {
    this.accionEnCurso.set(oferta.id);
    this.proveedoresApi.aceptar(oferta.id, etaMinutos, precio).subscribe({
      next: () => {
        this.accionEnCurso.set(null);
        this.cancelarAceptar();
        void this.toast.success(
          'Solicitud aceptada',
          `Quedaste comprometido a llegar en ${etaMinutos} min. Despacha el pedido cuando salga.`,
        );
        this.cargar();
      },
      error: (err: Error) => {
        this.accionEnCurso.set(null);
        void this.toast.error('No se pudo aceptar', this.mensajeError(err, 'aceptar'));
      },
    });
  }

  rechazar(oferta: OfertaInsumoResponse): void {
    this.accionEnCurso.set(oferta.id);
    this.proveedoresApi.rechazar(oferta.id).subscribe({
      next: () => {
        this.accionEnCurso.set(null);
        void this.toast.info('Solicitud rechazada', 'No quedas vinculado a esta entrega.');
        this.cargar();
      },
      error: (err: Error) => {
        this.accionEnCurso.set(null);
        void this.toast.error('No se pudo rechazar', this.mensajeError(err, 'rechazar'));
      },
    });
  }

  despachar(oferta: OfertaInsumoResponse): void {
    const requerimientoId = oferta.requerimiento?.id;
    if (!requerimientoId) {
      void this.toast.error('Sin requerimiento', 'La oferta no expone el requerimiento a despachar.');
      return;
    }
    this.accionEnCurso.set(oferta.id);
    this.proveedoresApi.despachar(requerimientoId).subscribe({
      next: () => {
        this.accionEnCurso.set(null);
        void this.toast.success('Pedido despachado', 'El técnico ya sabe que tu pedido va en camino.');
        this.cargar();
      },
      error: (err: Error) => {
        this.accionEnCurso.set(null);
        void this.toast.error('No se pudo despachar', this.mensajeError(err, 'despachar'));
        this.cargar();
      },
    });
  }

  entregar(oferta: OfertaInsumoResponse): void {
    const requerimientoId = oferta.requerimiento?.id;
    if (!requerimientoId) {
      void this.toast.error('Sin requerimiento', 'La oferta no expone el requerimiento a entregar.');
      return;
    }
    this.accionEnCurso.set(oferta.id);
    this.proveedoresApi.entregar(requerimientoId).subscribe({
      next: () => {
        this.accionEnCurso.set(null);
        void this.toast.success('Entrega confirmada', 'El requerimiento quedó marcado como ENTREGADO.');
        this.cargar();
      },
      error: (err: Error) => {
        this.accionEnCurso.set(null);
        void this.toast.error('No se pudo confirmar la entrega', this.mensajeError(err, 'entregar'));
      },
    });
  }

  private mensajeError(err: unknown, accion: 'aceptar' | 'rechazar' | 'despachar' | 'entregar'): string {
    if (err instanceof ApiHttpError) {
      switch (err.status) {
        case 400:
          return accion === 'aceptar'
            ? `Revisa el tiempo: debe estar entre 1 y ${ETA_MAXIMO_MINUTOS} minutos.`
            : mensajeErrorAccion(err);
        case 409:
          if (accion === 'aceptar') return 'Otra empresa tomó esta solicitud primero.';
          if (accion === 'despachar') {
            // El técnico pudo cambiar de proveedor con la bandeja del proveedor abierta.
            return err.message === PEDIDO_REEMPLAZADO ? err.message : 'Este pedido ya fue despachado.';
          }
          if (accion === 'entregar') return 'Despacha el pedido antes de confirmar la entrega.';
          return 'Esta solicitud ya fue gestionada por otro proveedor.';
        case 403:
          return 'Tu cuenta no está habilitada para operar despachos de insumos.';
        case 404:
          return accion === 'entregar'
            ? 'No existe un requerimiento asignado a tu empresa con ese identificador.'
            : 'La solicitud ya no está disponible.';
        default:
          return mensajeErrorAccion(err);
      }
    }
    return 'Ocurrió un error inesperado. Intenta de nuevo.';
  }

  etiquetaOferta(estado: OfertaInsumoEstado): string {
    switch (estado) {
      case 'PENDIENTE':
        return 'Pendiente';
      case 'ACEPTADA':
        return 'Aceptada';
      case 'RECHAZADO':
        return 'Rechazada';
      case 'EXPIRADA':
        return 'Expirada';
      case 'CANCELADA':
        return 'Cancelada';
      case 'REEMPLAZADA':
        return 'Reemplazada';
    }
  }

  tonoOferta(estado: OfertaInsumoEstado): string {
    switch (estado) {
      case 'PENDIENTE':
        return 'espera';
      case 'ACEPTADA':
        return 'ok';
      case 'RECHAZADO':
        return 'cerrada';
      default:
        return 'cerrada';
    }
  }

  etiquetaRequerimiento(estado: EstadoRequerimiento): string {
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
    }
  }
}
