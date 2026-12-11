import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { Router } from '@angular/router';
import {
  IonButton,
  IonFooter,
  IonHeader,
  IonIcon,
  IonToolbar,
  IonRefresher,
} from '@ionic/angular';
import { esErrorPerfilClienteFaltante } from '@core/errorStatus/perfil-cliente';
import { CategoriaServicio, EstadoOt, OtResponse } from '@core/models/common.models';
import { AuthService } from '@core/service/auth.service';
import { ETIQUETA_ESTADO_OT, tonoEstadoOt } from '@core/service/estado-ot';
import { ClientesApi } from '@core/service/clientes-api';
import { esOtActiva } from '@core/service/ots-cliente';
import { categoriaLabel } from '@core/ui/labels';
import { iconoCategoria as iconoDeCategoria } from '../../core/icono-categoria';
import { MarcaBarraComponent } from '../../shared/ui/marca-barra/marca-barra';
import { EmptyStateComponent } from '../../shared/ui/empty-state/empty-state';
import { ErrorAlertComponent } from '../../shared/ui/error-alert/error-alert';
import { PageComponent } from '../../shared/ui/page/page';
import { PriorityChipComponent } from '../../shared/ui/priority-chip/priority-chip.component';
import { SkeletonComponent } from '../../shared/ui/skeleton/skeleton';
import { Observable, tap, catchError, of, throwError } from 'rxjs';
import { ContenidoRecargaComponent, RecargarDirective } from '../../shared/recargar';

type FiltroHistorial = 'todas' | 'curso' | 'finalizadas' | 'canceladas';

/** Filtros del historial: los estados que el cliente reconoce, no los internos. */
const FILTROS: { id: FiltroHistorial; etiqueta: string; incluye: (ot: OtResponse) => boolean }[] = [
  { id: 'todas', etiqueta: 'Todas', incluye: () => true },
  { id: 'curso', etiqueta: 'En curso', incluye: (ot) => esOtActiva(ot) },
  { id: 'finalizadas', etiqueta: 'Finalizadas', incluye: (ot) => ot.estado === 'FINALIZADA' },
  { id: 'canceladas', etiqueta: 'Canceladas', incluye: (ot) => ot.estado === 'CANCELADA' || ot.estado === 'SIN_TECNICOS_DISPONIBLES' },
];

/**
 * Historial del cliente (antes «Mis equipos»): una tarjeta por orden, de la más
 * reciente a la más antigua. La ruta sigue siendo `/cliente/equipos`.
 * Estructura: `docs/superpowers/specs/2026-11-27-observaciones-historial-recarga-design.md`.
 */
@Component({
  selector: 'app-mobile-equipos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    IonRefresher,
    RecargarDirective,
    ContenidoRecargaComponent,
    DatePipe,
    IonButton,
    IonFooter,
    IonHeader,
    IonIcon,
    IonToolbar,
    PageComponent,
    SkeletonComponent,
    ErrorAlertComponent,
    EmptyStateComponent,
    PriorityChipComponent,
    MarcaBarraComponent,
  ],
  template: `
    <cd-page titulo="Historial">
      <ion-header class="cd-header" cdHeader>
        <ion-toolbar>
          <cd-marca chip="Cliente" />
        </ion-toolbar>
      </ion-header>

      <ion-refresher slot="fixed" [cdRecargar]="recargar">
        <cd-recarga-contenido />
      </ion-refresher>

      @if (cargando()) {
        <cd-skeleton label="Cargando tu historial" testId="equipos-cargando" />
      } @else if (sinPerfilCliente()) {
        <section class="cd-alerta cd-alerta--aviso" role="status" data-testid="equipos-sin-perfil">
          <h2 class="cd-alerta__titulo">Todavía no tienes perfil de cliente</h2>
          <p class="cd-alerta__texto">
            Necesitamos tus datos para guardar tus servicios. Los completas al pedir el primero.
          </p>
          <ion-button class="cd-cta" data-testid="equipos-crear-perfil" (click)="irASolicitar()">
            Pedir un servicio
          </ion-button>
        </section>
      } @else if (errorCarga()) {
        <cd-error-alert
          titulo="No pudimos cargar tu historial"
          texto="Revisa la conexión y vuelve a intentar. Tus órdenes siguen guardadas."
          testId="equipos-error"
          accionTestId="equipos-reintentar"
          (reintentar)="cargar()"
        />
      } @else if (!secciones().length) {
        <cd-empty-state
          titulo="Aún no tienes servicios"
          texto="Cuando pidas un técnico, la orden queda guardada aquí."
          icono="file-tray-outline"
          testId="equipos-vacio"
        />
      } @else {
        @if (filtros().length > 2) {
          <div class="cd-filtros-chips" role="group" aria-label="Filtrar órdenes" data-testid="historial-filtros">
            @for (opcion of filtros(); track opcion.id) {
              <button
                type="button"
                class="cd-filtro-chip"
                [attr.aria-pressed]="filtro() === opcion.id"
                [attr.data-testid]="'historial-filtro-' + opcion.id"
                (click)="filtrar(opcion.id)"
              >
                {{ opcion.etiqueta }} <span class="tnum">{{ opcion.total }}</span>
              </button>
            }
          </div>
        }
        @for (seccion of secciones(); track seccion.id) {
          <section class="cd-seccion" [attr.data-testid]="'historial-seccion-' + seccion.id">
            <header class="cd-seccion__cabecera">
              <h2 class="cd-seccion__titulo">{{ seccion.titulo }}</h2>
              <span class="cd-seccion__conteo tnum" [attr.aria-label]="seccion.ots.length + ' órdenes'">{{ seccion.ots.length }}</span>
            </header>
            @for (ot of seccion.ots; track ot.id) {
              <button
                type="button"
                class="cd-historial-card"
                data-testid="historial-ot"
                (click)="abrir(ot)"
              >
                <span class="cd-historial-card__cabecera">
                  <span class="cd-equipo__icono cd-historial-card__icono" aria-hidden="true">
                    <ion-icon aria-hidden="true" [name]="iconoCategoria(ot.categoriaServicio)"></ion-icon>
                  </span>
                  <span class="cd-historial-card__titulos">
                    <span class="cd-historial-card__titulo">{{ categoria(ot) }}</span>
                    @if (ot.codigo; as codigo) {
                      <span class="cd-ot__codigo">{{ codigo }}</span>
                    }
                  </span>
                  <ion-icon class="cd-historial-card__chevron" name="chevron-forward-outline" aria-hidden="true"></ion-icon>
                </span>
                <span class="cd-historial-card__chips">
                  <span [class]="'cd-chip cd-chip--' + tono(ot.estado)">{{ etiqueta(ot.estado) }}</span>
                  @if (activa(ot)) {
                    <app-priority-chip [prioridad]="ot.prioridad ?? 'MEDIA'" [conPalabra]="true" />
                  }
                </span>
                @if (ot.descripcionFalla) {
                  <span class="cd-historial-card__falla">{{ ot.descripcionFalla }}</span>
                }
                @if (ot.fechaCreacion || ot.direccion || ot.barrio) {
                  <span class="cd-historial-card__pie">
                    @if (ot.fechaCreacion; as fecha) {
                      <span class="cd-historial-card__dato">
                        <ion-icon name="calendar-outline" aria-hidden="true"></ion-icon>
                        <span class="tnum">{{ fecha | date: 'mediumDate' }}</span>
                      </span>
                    }
                    @if (ot.direccion || ot.barrio) {
                      <span class="cd-historial-card__dato cd-historial-card__lugar">
                        <ion-icon name="location-outline" aria-hidden="true"></ion-icon>
                        <span>{{ ot.direccion || ot.barrio }}</span>
                      </span>
                    }
                  </span>
                }
              </button>
            }
          </section>
        }
      }

      <ion-footer class="cd-footer" cdFooter>
        <ion-button
          expand="block"
          class="cd-cta"
          data-testid="equipos-solicitar"
          (click)="irASolicitar()"
        >
          <ion-icon slot="start" name="add-circle-outline" aria-hidden="true"></ion-icon>
          Pedir un técnico
        </ion-button>
      </ion-footer>
    </cd-page>
  `,
})
export class MobileEquiposPage implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly clientesApi = inject(ClientesApi);
  private readonly router = inject(Router);

  private readonly ots = signal<OtResponse[]>([]);

  readonly cargando = signal<boolean>(false);
  readonly errorCarga = signal<boolean>(false);
  /** 404 de perfil de cliente faltante: se ofrece completarlo, no un error. */
  readonly sinPerfilCliente = signal<boolean>(false);

  /** De la más reciente a la más antigua; sin fecha, al final. */
  private readonly ordenes = computed(() =>
    [...this.ots()].sort((a, b) => (b.fechaCreacion ?? '').localeCompare(a.fechaCreacion ?? '')),
  );

  /** Filtro elegido; «todas» por defecto. */
  readonly filtro = signal<FiltroHistorial>('todas');

  /** Chips con su conteo; un filtro sin órdenes no se ofrece (no lleva a un vacío). */
  readonly filtros = computed(() => {
    const ordenes = this.ordenes();
    return FILTROS.map((f) => ({ ...f, total: ordenes.filter(f.incluye).length })).filter(
      (f) => f.id === 'todas' || f.total > 0,
    );
  });

  /** Lo que se ve con el filtro aplicado. */
  private readonly visibles = computed(() => {
    const elegido = FILTROS.find((f) => f.id === this.filtro()) ?? FILTROS[0];
    return this.ordenes().filter(elegido.incluye);
  });

  /** Órdenes que siguen en curso, arriba: son las que el cliente vigila. */
  readonly activas = computed<OtResponse[]>(() => this.visibles().filter((ot) => esOtActiva(ot)));

  /** Finalizadas, canceladas y el resto: consulta, no seguimiento. */
  readonly anteriores = computed<OtResponse[]>(() => this.visibles().filter((ot) => !esOtActiva(ot)));

  /** Secciones con órdenes; una vacía no se pinta. */
  readonly secciones = computed(() =>
    [
      { id: 'activas', titulo: 'En curso', ots: this.activas() },
      { id: 'anteriores', titulo: 'Anteriores', ots: this.anteriores() },
    ].filter((seccion) => seccion.ots.length > 0),
  );

  /** Deslizar: solo cambia los datos si llega la respuesta. */
  readonly recargar = (): Observable<unknown> =>
    this.clientesApi.getOtsPorCliente(String(this.authService.currentUser()?.id ?? '')).pipe(
      tap((ots) => {
        this.ots.set(ots);
        this.errorCarga.set(false);
        this.sinPerfilCliente.set(false);
      }),
      catchError((err: unknown) => {
        // Sin perfil de cliente no es una falla: se muestra su aviso.
        if (!esErrorPerfilClienteFaltante(err)) return throwError(() => err);
        this.sinPerfilCliente.set(true);
        return of(null);
      }),
    );

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.cargando.set(true);
    this.errorCarga.set(false);
    this.sinPerfilCliente.set(false);
    this.clientesApi.getOtsPorCliente(String(this.authService.currentUser()?.id ?? '')).subscribe({
      next: (ots) => {
        this.ots.set(ots);
        this.cargando.set(false);
      },
      error: (err: unknown) => {
        this.ots.set([]);
        this.cargando.set(false);
        if (esErrorPerfilClienteFaltante(err)) {
          this.sinPerfilCliente.set(true);
          return;
        }
        this.errorCarga.set(true);
      },
    });
  }

  filtrar(id: FiltroHistorial): void {
    this.filtro.set(id);
  }

  categoria(ot: OtResponse): string {
    return categoriaLabel(ot.categoriaServicio);
  }

  activa(ot: OtResponse): boolean {
    return esOtActiva(ot);
  }

  etiqueta(estado: EstadoOt): string {
    return ETIQUETA_ESTADO_OT[estado] ?? estado;
  }

  tono(estado: EstadoOt): string {
    return tonoEstadoOt(estado);
  }

  /** Icono decorativo por categoría; el contenedor va con aria-hidden. */
  iconoCategoria(categoria: CategoriaServicio): string {
    return iconoDeCategoria(categoria);
  }

  abrir(ot: OtResponse): void {
    void this.router.navigate(['/cliente/ot', ot.id]);
  }

  irASolicitar(): void {
    void this.router.navigate(['/cliente/solicitar']);
  }
}
