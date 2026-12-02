import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { IonIcon } from '@ionic/angular';
import { EstadoOt, HistorialOtItem } from '@core/models/common.models';
import { ETIQUETA_ESTADO_OT, tonoEstadoOt } from '@core/service/estado-ot';
import { TimelinePaso, calcularPasosTimeline } from '@core/service/ot-timeline';

/** Web icon (PrimeIcons key) → ionicons name. */
const ICONO_PASO: Readonly<Record<string, string>> = {
  'file-plus': 'document-text-outline',
  compass: 'compass-outline',
  user: 'person-outline',
  truck: 'car-outline',
  wrench: 'build-outline',
  hammer: 'hammer-outline',
  verified: 'checkmark-circle-outline',
};

/**
 * A6 — Timeline del ciclo operativo.
 *
 * Misma regla que la web (`@core/service/ot-timeline`): los pasos, su orden y
 * su estado de completado/actual salen de la función compartida. Este
 * componente solo les pone piel móvil (ionicons, línea vertical con horas).
 */
@Component({
  selector: 'app-ot-timeline',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [DatePipe, IonIcon],
  template: `
    <section class="cd-timeline" aria-label="Estado del servicio">
      <div class="cd-timeline__encabezado">
        <div>
          <h2 class="cd-timeline__titulo">Ciclo del servicio</h2>
          <p class="cd-timeline__nota">Dónde está tu orden, paso a paso.</p>
        </div>
      </div>

      <button
        type="button"
        class="cd-timeline__resumen"
        [class.is-abierto]="abierto()"
        [attr.aria-expanded]="abierto()"
        aria-controls="cd-timeline-detalle"
        data-testid="timeline-resumen"
        (click)="alternar()"
      >
        @if (pasoActual(); as actual) {
          <span class="cd-timeline__nodo cd-timeline__nodo--actual" aria-hidden="true">
            <ion-icon aria-hidden="true" [name]="iconoActual(actual)"></ion-icon>
          </span>
          <span class="cd-timeline__resumen-texto">
            <span class="cd-timeline__resumen-etiqueta" data-testid="timeline-actual">{{ actual.label }}</span>
            <span class="cd-timeline__resumen-progreso tnum" data-testid="timeline-progreso">
              Paso {{ numeroPaso() }} de {{ steps().length }}@if (horaDePaso(actual); as hora) { · {{ hora | date: 'short' }}}
            </span>
          </span>
        } @else {
          <span class="cd-timeline__resumen-texto">
            <span data-testid="timeline-actual">
              <span class="cd-chip cd-chip--{{ tono() }}">{{ etiquetaEstado() }}</span>
            </span>
          </span>
        }
        <ion-icon class="cd-timeline__chevron" name="chevron-down-outline" aria-hidden="true"></ion-icon>
      </button>

      @if (abierto()) {
        <div id="cd-timeline-detalle" class="cd-timeline__detalle">
          <ol class="cd-timeline__pasos" data-testid="timeline-pasos">
            @for (paso of steps(); track paso.estado) {
              <li
                class="cd-timeline__paso"
                [class.is-current]="paso.isCurrent"
                [class.is-completed]="paso.isCompleted"
                [attr.data-testid]="'timeline-paso-' + paso.estado"
              >
                <span class="cd-timeline__nodo" aria-hidden="true">
                  <ion-icon aria-hidden="true" [name]="icono(paso)"></ion-icon>
                </span>
                <span class="cd-timeline__etiqueta">{{ paso.label }}</span>
                @if (horaDePaso(paso); as hora) {
                  <span class="cd-timeline__hora tnum">{{ hora | date: 'short' }}</span>
                }
              </li>
            }
          </ol>

          @if (historial().length > 0) {
            <details class="cd-timeline__historial" data-testid="timeline-historial">
              <summary class="cd-timeline__historial-toggle">
                Historial de estados ({{ historial().length }})
              </summary>
              <ul class="cd-timeline__historial-lista">
                @for (item of historial(); track item.fecha) {
                  <li class="cd-timeline__historial-item">
                    <span class="cd-timeline__actor">{{ item.actor || 'SISTEMA' }}</span>
                    <div class="cd-timeline__historial-cuerpo">
                      <div class="cd-timeline__historial-fila">
                        <strong>{{ item.estado }}</strong>
                        <span class="cd-timeline__historial-fecha">{{ item.fecha | date: 'medium' }}</span>
                      </div>
                      @if (item.motivo) {
                        <p class="cd-timeline__historial-motivo">{{ item.motivo }}</p>
                      }
                    </div>
                  </li>
                }
              </ul>
            </details>
          }
        </div>
      }
    </section>
  `,
})
export class OtTimelineComponent {
  readonly estadoActual = input.required<EstadoOt>();
  readonly historial = input<HistorialOtItem[]>([]);

  readonly steps = computed<TimelinePaso[]>(() => calcularPasosTimeline(this.estadoActual()));
  readonly etiquetaEstado = computed(() => ETIQUETA_ESTADO_OT[this.estadoActual()]);
  readonly tono = computed(() => tonoEstadoOt(this.estadoActual()));

  /** Plegado por defecto: el cliente ve solo dónde va su orden. */
  readonly abierto = signal(false);

  /** Paso en curso; null fuera del ciclo (cancelada, en disputa, sin técnicos). */
  readonly pasoActual = computed<TimelinePaso | null>(() => this.steps().find((p) => p.isCurrent) ?? null);

  /** Posición 1-based del paso actual; 0 fuera del ciclo. */
  readonly numeroPaso = computed(() => {
    const actual = this.pasoActual();
    return actual ? this.steps().indexOf(actual) + 1 : 0;
  });

  alternar(): void {
    this.abierto.update((v) => !v);
  }

  /**
   * Cuándo entró la orden a ese paso, según el historial (la vez más reciente).
   * Un paso no alcanzado no la muestra, aunque tenga una entrada vieja.
   */
  protected horaDePaso(paso: TimelinePaso): string | null {
    if (!paso.isCompleted && !paso.isCurrent) return null;
    return this.historial()
      .filter((item) => item.estado === paso.estado)
      .reduce<string | null>(
        (ultima, item) => (!ultima || Date.parse(item.fecha) > Date.parse(ultima) ? item.fecha : ultima),
        null,
      );
  }

  protected iconoActual(paso: TimelinePaso): string {
    return ICONO_PASO[paso.icon] ?? 'ellipse-outline';
  }

  protected icono(paso: TimelinePaso): string {
    if (paso.isCompleted && !paso.isCurrent) {
      return 'checkmark-outline';
    }
    return ICONO_PASO[paso.icon] ?? 'ellipse-outline';
  }
}
