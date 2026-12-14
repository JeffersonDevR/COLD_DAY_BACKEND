package com.sena.cold_day.core.modules.pagos.infrastructure.gateway;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.services.PasarelaPagoPort;

/**
 * Adaptador simulado de pasarela de pago para desarrollo y pruebas sin cuenta
 * de terceros. Cuando se integre Wompi/MercadoPago/etc., basta con registrar otro
 * bean {@link PasarelaPagoPort} bajo {@code app.pagos.proveedor=<nombre>}.
 */
@Component
@ConditionalOnProperty(name = "app.pagos.proveedor", havingValue = "simulado", matchIfMissing = true)
public class SimuladorPasarelaPagoAdapter implements PasarelaPagoPort {

    public static final String PROVEEDOR = "SIMULADO";
    private final byte[] secretBytes;

    public SimuladorPasarelaPagoAdapter(
            @Value("${app.pagos.webhook-secret:dev-pagos-webhook-secret}") String secret) {
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public String nombreProveedor() {
        return PROVEEDOR;
    }

    @Override
    public IntencionPago crearIntencion(Pago pago, String urlRetorno) {
        String referencia = "SIM-" + UUID.randomUUID();
        String checkoutUrl = "/api/v1/pagos/" + pago.getId().valor() + "/simular";
        return new IntencionPago(referencia, checkoutUrl);
    }

    @Override
    public boolean verificarFirmaWebhook(String referenciaExterna, String estadoExterno,
            BigDecimal monto, String moneda, long timestamp, String firma) {
        if (referenciaExterna == null || estadoExterno == null || monto == null
                || moneda == null || firma == null || firma.isBlank()) {
            return false;
        }
        String esperada = firmar(referenciaExterna, estadoExterno, monto, moneda, timestamp);
        return MessageDigest.isEqual(
                esperada.getBytes(StandardCharsets.UTF_8),
                firma.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public boolean reembolsar(String referenciaExterna, BigDecimal monto) {
        return referenciaExterna != null && monto != null && monto.signum() > 0;
    }

    public String firmar(String referenciaExterna, String estadoExterno,
            BigDecimal monto, String moneda, long timestamp) {
        try {
            String payload = referenciaExterna + "|" + estadoExterno + "|"
                    + monto.stripTrailingZeros().toPlainString() + "|" + moneda.toUpperCase() + "|" + timestamp;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("No fue posible firmar el webhook simulado", e);
        }
    }
}
