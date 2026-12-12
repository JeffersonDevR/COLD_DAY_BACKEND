import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  PLATFORM_ID,
  afterNextRender,
  effect,
  inject,
  input,
  output,
  viewChild,
} from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { IonIcon, IonSpinner } from '@ionic/angular';
import { MAPA_MOTOR } from '@core/maps/mapa-motor.token';
import type { MapaInstancia } from '@core/maps/mapa-motor';
import { MapaConfigService } from '@core/service/mapa-config.service';
import { Point } from '@core/models/common.models';

/** Diferencia mínima (grados, ~1 m) para considerar que el punto cambió. */
const TOLERANCIA = 0.00001;

/**
 * Elegir el punto exacto del servicio: pin fijo en el centro y el cliente mueve
 * el mapa debajo. Al soltar, emite el centro como el nuevo punto.
 *
 * Degradación honesta: si el mapa no carga, no se pinta nada falso; el punto
 * que ya se fijó con la dirección o el GPS sigue valiendo.
 */
@Component({
  selector: 'app-mapa-pin',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [IonIcon, IonSpinner],
  template: `
    @if (motor.listo()) {
      <div class="cd-mapa-pin">
        <div
          #mapaEl
          class="cd-mapa-pin__lienzo"
          role="application"
          aria-label="Mapa para ajustar el punto del servicio"
        ></div>
        <ion-icon class="cd-mapa-pin__pin" name="location" aria-hidden="true"></ion-icon>
      </div>
      <p class="cd-ayuda">Mueve el mapa para dejar el pin justo en la entrada.</p>
    } @else if (motor.cargando()) {
      <div class="cd-mapa-pin cd-mapa-pin--cargando">
        <ion-spinner name="dots"></ion-spinner>
        <p class="cd-ayuda">Cargando mapa…</p>
      </div>
    }
  `,
})
export class MapaPinComponent {
  readonly motor = inject(MAPA_MOTOR);
  private readonly mapaConfig = inject(MapaConfigService);
  private readonly esNavegador = isPlatformBrowser(inject(PLATFORM_ID));

  /** Punto actual del servicio; el mapa se centra en él cuando cambia desde fuera. */
  readonly punto = input.required<Point>();
  readonly puntoMovido = output<Point>();

  private readonly mapaEl = viewChild<ElementRef<HTMLDivElement>>('mapaEl');
  private instancia: MapaInstancia | null = null;
  private elementoActual: HTMLDivElement | null = null;
  /** Último punto que salió del propio mapa: no se recentra sobre sí mismo. */
  private ultimoEmitido: Point | null = null;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.descartar());

    afterNextRender(() => {
      if (this.esNavegador) void this.motor.cargar();
    });

    effect(() => {
      const punto = this.punto();
      if (!this.motor.listo()) return;
      const el = this.mapaEl()?.nativeElement;
      if (!el) return;
      if (el !== this.elementoActual) {
        this.descartar();
        this.elementoActual = el;
      }
      const centro = { lat: punto.latitud, lng: punto.longitud };
      if (!this.instancia) {
        this.instancia = this.motor.crear(el, {
          centro,
          zoom: 17,
          zoomMin: 12,
          zoomMax: 19,
          limites: this.mapaConfig.bounds(),
        });
        this.instancia.alMoverCentro?.((c) => {
          const nuevo = { latitud: c.lat, longitud: c.lng };
          if (iguales(nuevo, this.punto())) return;
          this.ultimoEmitido = nuevo;
          this.puntoMovido.emit(nuevo);
        });
        return;
      }
      if (!this.ultimoEmitido || !iguales(punto, this.ultimoEmitido)) {
        this.instancia.centrarEn(centro);
      }
    });
  }

  private descartar(): void {
    this.instancia?.destruir();
    this.instancia = null;
    this.elementoActual = null;
  }
}

function iguales(a: Point, b: Point): boolean {
  return (
    Math.abs(a.latitud - b.latitud) < TOLERANCIA && Math.abs(a.longitud - b.longitud) < TOLERANCIA
  );
}
