import { CdkTrapFocus } from '@angular/cdk/a11y';
import { Directive, inject, output } from '@angular/core';

/**
 * Panel de un modal (DESIGN.md §5): se anuncia como diálogo, atrapa el foco,
 * lo devuelve al cerrar y pide cierre con Escape. El título va en
 * `aria-labelledby`.
 */
@Directive({
  selector: '[appDialogo]',
  hostDirectives: [CdkTrapFocus],
  host: {
    role: 'dialog',
    'aria-modal': 'true',
    '(document:keydown.escape)': 'cerrar.emit()',
  },
})
export class Dialogo {
  readonly cerrar = output<void>();

  constructor() {
    inject(CdkTrapFocus).autoCapture = true;
  }
}
