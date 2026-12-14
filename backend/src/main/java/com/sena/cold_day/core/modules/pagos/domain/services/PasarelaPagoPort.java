package com.sena.cold_day.core.modules.pagos.domain.services;

import java.math.BigDecimal;

import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;

/**
 * Puerto de pasarela de pago. Cualquier proveedor (simulado, Wompi, MercadoPago, etc.)
 * implementa esta interfaz sin acoplar el dominio ni los casos de uso.
 */
public interface PasarelaPagoPort {

    String nombreProveedor();

    IntencionPago crearIntencion(Pago pago, String urlRetorno);

    boolean verificarFirmaWebhook(String referenciaExterna, String estadoExterno,
            BigDecimal monto, String moneda, long timestamp, String firma);

    boolean reembolsar(String referenciaExterna, BigDecimal monto);

    record IntencionPago(String referenciaExterna, String checkoutUrl) {
    }
}
