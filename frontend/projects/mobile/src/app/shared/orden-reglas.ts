import { OtResponse } from '@core/models/common.models';
import { ETIQUETA_ESTADO_OT } from '@core/service/estado-ot';

/** Lo que el cliente tiene que hacer con una orden. */
export type AccionOt = 'pagar-visita' | 'presupuesto' | 'acta' | 'repetir' | null;

/** Pagar una cancelada o disputada reabre el despacho; una asignada habilita el desplazamiento. */
export function puedePagarVisita(ot: OtResponse): boolean {
  if (ot.estado === 'CANCELADA' || ot.estado === 'DISPUTADA') return true;
  return ot.estado === 'ASIGNADA' && ot.visitaPagada === false;
}

export function accionOtCliente(ot: OtResponse): AccionOt {
  if (puedePagarVisita(ot)) return 'pagar-visita';
  if (ot.estado === 'EN_DIAGNOSTICO' && ot.diagnostico) return 'presupuesto';
  if (ot.estado === 'SIN_TECNICOS_DISPONIBLES') return 'repetir';
  return ot.estado === 'FINALIZADA' ? 'acta' : null;
}

/**
 * Lo que paga el cliente: presupuesto más la visita registrada en la orden (la misma
 * suma de diagnóstico y pago). `null` sin presupuesto.
 */
export function totalConVisita(ot: OtResponse): number | null {
  return ot.presupuesto ? ot.presupuesto.total + (ot.tarifaVisita ?? 0) : null;
}

/**
 * Lo que queda por pagar cuando la visita ya se cobró: solo el presupuesto.
 * `null` si no hay nada que descontar. La comisión no cambia: es del total.
 */
export function saldoSinVisita(
  ot: OtResponse,
  tarifa: number | null | undefined = ot.tarifaVisita,
): number | null {
  if (ot.estado === 'CANCELADA' || !ot.visitaPagada || !ot.presupuesto || tarifa == null) return null;
  return ot.presupuesto.total;
}

/** En una finalizada no se afirma qué se cobró: solo cuánto es sin la visita. */
export function etiquetaSaldo(ot: OtResponse): string {
  return ot.estado === 'FINALIZADA' ? 'Saldo sin la visita' : 'Por pagar';
}

/** El total solo se llama «con visita» cuando la orden ya tiene su tarifa. */
export function etiquetaTotal(ot: OtResponse): string {
  return ot.tarifaVisita != null ? 'Total con visita' : 'Total cotizado';
}

/** El dato grande de la orden: lo primero que se lee. */
export function tituloEstadoOt(ot: OtResponse): string {
  if (ot.estado === 'SOLICITADA' || ot.estado === 'BUSCANDO_TECNICO') return 'Buscando técnico';
  // Desde el diagnóstico la llegada es noticia vieja: se dice el estado.
  if (ot.llegadaEn && (ot.estado === 'ASIGNADA' || ot.estado === 'EN_CAMINO')) {
    return 'El técnico llegó';
  }
  return ETIQUETA_ESTADO_OT[ot.estado];
}
