/** WhatsApp que la empresa publica en su landing (`landing/index.html`). */
const WHATSAPP_SOPORTE = '573108492014';

export function enlaceSoporte(codigoOt?: string): string {
  const texto = codigoOt
    ? `Hola, tengo un problema con la orden ${codigoOt}.`
    : 'Hola, necesito ayuda con la app.';
  return `https://wa.me/${WHATSAPP_SOPORTE}?text=${encodeURIComponent(texto)}`;
}
