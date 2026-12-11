import { A11yModule } from '@angular/cdk/a11y';
import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core';
import { IonButton } from '@ionic/angular';
import { MedioPago } from '@core/models/common.models';

/**
 * Hoja de confirmación para acciones que mueven dinero o no tienen vuelta:
 * muestra el valor y la consecuencia antes de actuar. Si pide medio de pago no
 * preselecciona ninguno (DESIGN §5).
 */
@Component({
  selector: 'cd-confirmar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [A11yModule, IonButton],
  template: `
    <div class="cd-modal__overlay" role="presentation">
      <div
        class="cd-modal"
        role="dialog"
        aria-modal="true"
        aria-labelledby="confirmar-titulo"
        cdkTrapFocus
        cdkTrapFocusAutoCapture
        (keydown.escape)="cerrar.emit()"
        data-testid="confirmar"
      >
        <div class="cd-modal__encabezado">
          <h2 id="confirmar-titulo">{{ titulo() }}</h2>
        </div>
        @if (valor()) {
          <p class="cd-dato__grande tnum">{{ valor() }}</p>
        }
        <p class="cd-modal__texto">{{ texto() }}</p>
        @if (pedirMedio()) {
          <div class="cd-pago__medios" role="group" aria-label="Medio de pago">
            @for (opcion of medios; track opcion.valor) {
              <button
                type="button"
                class="cd-chip-pago"
                [class.cd-chip-pago--activo]="medio() === opcion.valor"
                [attr.aria-pressed]="medio() === opcion.valor"
                [attr.data-testid]="'medio-' + opcion.valor.toLowerCase()"
                (click)="medio.set(opcion.valor)"
              >
                {{ opcion.etiqueta }}
              </button>
            }
          </div>
          @if (!medio()) {
            <p class="cd-ayuda" data-testid="confirmar-falta-medio">Elige el medio de pago.</p>
          }
        }
        <div class="cd-modal__acciones">
          <ion-button fill="clear" color="medium" data-testid="confirmar-volver" (click)="cerrar.emit()">
            Volver
          </ion-button>
          <ion-button
            class="cd-cta"
            data-testid="confirmar-aceptar"
            [disabled]="pedirMedio() && !medio()"
            (click)="aceptar()"
          >
            {{ accion() }}
          </ion-button>
        </div>
      </div>
    </div>
  `,
})
export class ConfirmarComponent {
  readonly titulo = input.required<string>();
  readonly texto = input.required<string>();
  readonly accion = input.required<string>();
  readonly valor = input<string | null>(null);
  readonly pedirMedio = input(false);
  readonly confirmar = output<MedioPago | null>();
  readonly cerrar = output<void>();

  readonly medio = signal<MedioPago | null>(null);
  readonly medios: readonly { valor: MedioPago; etiqueta: string }[] = [
    { valor: 'EFECTIVO', etiqueta: 'Efectivo' },
    { valor: 'TRANSFERENCIA', etiqueta: 'Transferencia' },
  ];

  aceptar(): void {
    if (this.pedirMedio() && !this.medio()) return;
    this.confirmar.emit(this.medio());
  }
}
