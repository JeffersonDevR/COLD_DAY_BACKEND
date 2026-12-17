import { CurrencyPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { IonButton, IonIcon, IonSpinner } from '@ionic/angular';
import { catchError, of } from 'rxjs';
import { mensajeErrorAccion } from '@core/alertas/mensaje-error';
import { PagoIniciadoDto, PagosApi, TipoPago } from '@core/service/pagos-api';
import { MobileToastService } from '../../../core/toast.service';

/**
 * Componente reutilizable para iniciar pagos con Wompi en la app móvil.
 * Abre Wompi Web Checkout con todos los medios habilitados (Tarjeta, PSE, Nequi,
 * Bancolombia, Daviplata) y permite consultar el estado actualizado del pago.
 */
@Component({
  selector: 'cd-pago-wompi',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CurrencyPipe, IonButton, IonIcon, IonSpinner],
  template: `
    <section class="cd-card" data-testid="pago-wompi-card">
      <p class="cd-eyebrow">Pago en línea · Wompi</p>
      <p class="cd-muted">
        Paga de forma segura con tarjeta de crédito/débito, PSE, Nequi, Bancolombia o Daviplata.
      </p>

      @if (pagoActual(); as pago) {
        <div class="cd-modo" data-testid="pago-wompi-estado">
          <span class="cd-modo__texto">
            <span class="cd-modo__nombre">Estado: {{ pago.estado }}</span>
            <span class="cd-modo__nota">
              Total: {{ pago.valorTotal | currency: 'COP' : 'symbol-narrow' : '1.0-0' : 'es-CO' }}
              · Ref. {{ pago.referenciaExterna }}
            </span>
          </span>
        </div>
      }

      @if (!estaAprobado()) {
        <ion-button
          expand="block"
          class="cd-cta"
          data-testid="btn-pagar-wompi"
          [disabled]="iniciando() || monto() <= 0"
          (click)="iniciarPago()"
        >
          @if (iniciando()) {
            <ion-spinner name="dots" aria-hidden="true"></ion-spinner>
          } @else {
            <ion-icon slot="start" name="card-outline" aria-hidden="true"></ion-icon>
            {{ etiqueta() }}
          }
        </ion-button>
      }

      @if (pagoActual() && !estaAprobado()) {
        <ion-button
          expand="block"
          fill="outline"
          data-testid="btn-verificar-pago"
          [disabled]="consultando()"
          (click)="consultarEstado()"
        >
          @if (consultando()) {
            <ion-spinner name="dots" aria-hidden="true"></ion-spinner>
          } @else {
            Verificar estado del pago
          }
        </ion-button>
      }
    </section>
  `,
})
export class PagoWompiComponent implements OnInit {
  private readonly pagosApi = inject(PagosApi);
  private readonly toast = inject(MobileToastService);

  readonly otId = input.required<string>();
  readonly tipo = input<TipoPago>('SALDO');
  readonly monto = input.required<number>();
  readonly etiqueta = input<string>('Pagar con Wompi');

  protected readonly iniciando = signal(false);
  protected readonly consultando = signal(false);
  protected readonly pagoActual = signal<PagoIniciadoDto | null>(null);
  protected readonly estaAprobado = computed(() => this.pagoActual()?.estado === 'APROBADO');

  ngOnInit(): void {
    this.consultarEstado();
  }

  protected iniciarPago(): void {
    if (this.iniciando() || this.monto() <= 0) return;
    this.iniciando.set(true);

    const idempotencyKey = `mob-${this.otId()}-${this.tipo()}-${Date.now()}`;
    const urlRetorno = typeof window !== 'undefined' ? window.location.href : undefined;

    this.pagosApi
      .iniciarPago({
        otId: this.otId(),
        tipo: this.tipo(),
        monto: this.monto(),
        idempotencyKey,
        urlRetorno,
      })
      .subscribe({
        next: (pago) => {
          this.pagoActual.set(pago);
          this.iniciando.set(false);
          if (pago.checkoutUrl && typeof window !== 'undefined') {
            window.open(pago.checkoutUrl, '_blank', 'noopener,noreferrer');
          }
        },
        error: (err) => {
          this.iniciando.set(false);
          void this.toast.error('No pudimos iniciar el pago', mensajeErrorAccion(err));
        },
      });
  }

  protected consultarEstado(): void {
    if (this.consultando()) return;
    this.consultando.set(true);
    this.pagosApi
      .listarPorOt(this.otId())
      .pipe(catchError(() => of([] as readonly PagoIniciadoDto[])))
      .subscribe((pagos) => {
        const delTipo = pagos.filter((p) => p.tipo === this.tipo());
        const aprobado = delTipo.find((p) => p.estado === 'APROBADO');
        this.pagoActual.set(aprobado ?? delTipo[0] ?? null);
        this.consultando.set(false);
      });
  }
}
