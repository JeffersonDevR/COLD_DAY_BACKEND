import { ChangeDetectionStrategy, Component, input } from '@angular/core';

export interface DesgloseNota {
  texto: string;
  tono?: 'aviso' | 'ok';
  testId?: string;
}

export interface DesgloseFila {
  nombre: string;
  valor: string;
  valorTestId?: string;
  /** Fila de la visita: lleva el fondo de acento. */
  visita?: boolean;
  /** Estado corto (chip): el estado se lee del texto y del tinte, no del color solo. */
  estado?: { texto: string; tono: 'ok' | 'espera' };
  notas?: DesgloseNota[];
  insumos?: { cantidad: number | string; descripcion: string }[];
  insumosTestId?: string;
}

export interface DesgloseTotal {
  etiqueta: string;
  valor: string;
  valorTestId?: string;
  testId?: string;
}

/**
 * Desglose de precios compartido por el pago (A8) y el diagnóstico (A7):
 * filas con nombre, valor, estado en chip y notas cortas, y el total.
 * Solo presenta: no calcula ni formatea dinero.
 */
@Component({
  selector: 'cd-desglose',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="cd-desglose">
      @for (fila of filas(); track fila.nombre) {
        <div class="cd-desglose__fila" [class.cd-desglose__fila--visita]="fila.visita">
          <div class="cd-desglose__detalle">
            <span class="cd-desglose__nombre">{{ fila.nombre }}</span>
            @if (fila.estado; as estado) {
              <span class="cd-chip cd-chip--{{ estado.tono }} cd-desglose__estado">{{
                estado.texto
              }}</span>
            }
            @for (nota of fila.notas ?? []; track $index) {
              <p
                class="cd-desglose__nota"
                [class.cd-desglose__nota--aviso]="nota.tono === 'aviso'"
                [class.cd-desglose__nota--ok]="nota.tono === 'ok'"
                [attr.data-testid]="nota.testId ?? null"
              >{{ nota.texto }}</p>
            }
            @if (fila.insumos?.length) {
              <ul class="cd-desglose__insumos" [attr.data-testid]="fila.insumosTestId ?? null">
                @for (linea of fila.insumos; track $index) {
                  <li>
                    <span class="cd-desglose__insumo-cantidad">{{ linea.cantidad }} ×</span>
                    <span>{{ linea.descripcion }}</span>
                  </li>
                }
              </ul>
            }
          </div>
          <span class="cd-desglose__valor" [attr.data-testid]="fila.valorTestId ?? null">{{
            fila.valor
          }}</span>
        </div>
      }

      <div class="cd-desglose__total">
        <span>{{ total().etiqueta }}</span>
        <strong [attr.data-testid]="total().valorTestId ?? null">{{ total().valor }}</strong>
      </div>

      @if (abonada(); as ab) {
        <div class="cd-desglose__fila" [attr.data-testid]="ab.testId ?? null">
          <div class="cd-desglose__detalle">
            <span class="cd-desglose__nombre">{{ ab.nombre }}</span>
          </div>
          <span class="cd-desglose__valor">− {{ ab.valor }}</span>
        </div>
      }
      @if (saldo(); as s) {
        <div class="cd-desglose__total" [attr.data-testid]="s.testId ?? null">
          <span>{{ s.etiqueta }}</span>
          <strong [attr.data-testid]="s.valorTestId ?? null">{{ s.valor }}</strong>
        </div>
      }
    </div>
  `,
})
export class DesgloseComponent {
  readonly filas = input.required<DesgloseFila[]>();
  readonly total = input.required<DesgloseTotal>();
  /** Visita ya pagada que se descuenta (solo cuando aplica). */
  readonly abonada = input<{ nombre: string; valor: string; testId?: string } | null>(null);
  /** Saldo por pagar tras descontar la visita. */
  readonly saldo = input<DesgloseTotal | null>(null);
}
