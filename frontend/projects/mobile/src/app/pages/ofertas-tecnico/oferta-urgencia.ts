import { OfertaTecnicoResponse } from '@core/models/common.models';

/** Nivel de urgencia del vencimiento: define el color de la barra (nunca solo color: el texto se conserva). */
export type UrgenciaOferta = 'normal' | 'alta' | 'critica';

/** Bajo 2 min la oferta es «alta» (ámbar); bajo 30 s «crítica» (rojo). */
export function urgenciaOferta(segundos: number): UrgenciaOferta {
  if (segundos < 30) return 'critica';
  if (segundos < 120) return 'alta';
  return 'normal';
}

/**
 * Recuerda el mayor `segundosRestantes` visto por oferta: el backend no manda la
 * vigencia total, así que la barra se mide contra el primer valor observado.
 */
export class VigenciaOfertas {
  private readonly maximos = new Map<string, number>();

  registrar(ofertas: readonly OfertaTecnicoResponse[]): void {
    for (const o of ofertas) {
      this.maximos.set(o.id, Math.max(this.maximos.get(o.id) ?? 0, o.segundosRestantes));
    }
  }

  /** Porcentaje (0-100) de tiempo que queda. */
  porcentaje(oferta: OfertaTecnicoResponse): number {
    const total = Math.max(this.maximos.get(oferta.id) ?? 0, oferta.segundosRestantes, 1);
    return Math.min(100, Math.max(0, (oferta.segundosRestantes / total) * 100));
  }
}
