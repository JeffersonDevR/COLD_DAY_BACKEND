/** WhatsApp que la empresa publica en su landing (`landing/index.html`). */
const WHATSAPP_SOPORTE = '573108492014';

export function enlaceSoporte(codigoOt: string): string {
  const texto = `Hola, tengo un problema con la orden ${codigoOt}.`;
  return `https://wa.me/${WHATSAPP_SOPORTE}?text=${encodeURIComponent(texto)}`;
}
