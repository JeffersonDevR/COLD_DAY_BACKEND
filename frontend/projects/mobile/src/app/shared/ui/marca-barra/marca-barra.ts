import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/**
 * Barra de marca del sistema: marca Cold Day y chip de modo. Es el estándar de
 * las pantallas de tabs; el título de la pantalla va en el contenido, así que
 * aquí no se repite (DESIGN §5).
 */
@Component({
  selector: 'cd-marca',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="cd-marca" [attr.data-testid]="testId() ?? null">
      <div class="cd-marca__identidad">
        <span class="cd-marca__logo" aria-hidden="true">
          <span class="cd-marca__copo"></span>
        </span>
        <p class="cd-marca__nombre">Cold Day</p>
      </div>
      @if (chip()) {
        <span
          class="cd-chip cd-chip--activo"
          [attr.data-testid]="chipTestId() ?? null"
        >{{ chip() }}</span>
      }
    </div>
  `,
})
export class MarcaBarraComponent {
  /** Chip de contexto (modo o estado); vacío lo oculta. */
  readonly chip = input('');
  readonly chipTestId = input<string | null>(null);
  readonly testId = input<string | null>(null);
}
