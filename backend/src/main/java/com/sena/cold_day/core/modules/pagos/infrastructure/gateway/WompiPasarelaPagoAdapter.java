package com.sena.cold_day.core.modules.pagos.infrastructure.gateway;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.services.PasarelaPagoPort;

import tools.jackson.databind.JsonNode;

/**
 * Adaptador real para Wompi Colombia (sandbox y produccion).
 * Se activa con {@code app.pagos.proveedor=wompi} y falla al arrancar si faltan claves.
 */
@Component
@ConditionalOnProperty(name = "app.pagos.proveedor", havingValue = "wompi")
@EnableConfigurationProperties(WompiProperties.class)
public class WompiPasarelaPagoAdapter implements PasarelaPagoPort {

    public static final String PROVEEDOR = "WOMPI";

    private final WompiProperties props;

    public WompiPasarelaPagoAdapter(WompiProperties props) {
        if (props == null || isBlank(props.publicKey()) || isBlank(props.integritySecret())
                || isBlank(props.eventsSecret())) {
            throw new IllegalStateException(
                    "APP_PAGOS_PROVEEDOR=wompi requiere WOMPI_PUBLIC_KEY, WOMPI_INTEGRITY_SECRET y WOMPI_EVENTS_SECRET");
        }
        this.props = props;
    }

    @Override
    public String nombreProveedor() {
        return PROVEEDOR;
    }

    @Override
    public IntencionPago crearIntencion(Pago pago, String urlRetorno) {
        String referencia = "CD-" + pago.getId().valor();
        long amountInCents = aCentavos(pago.getMonto());
        String currency = pago.getMoneda().toUpperCase(Locale.ROOT);
        String integrity = generarFirmaIntegridad(referencia, amountInCents, currency);

        UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(props.checkoutUrl())
                .queryParam("public-key", props.publicKey())
                .queryParam("currency", currency)
                .queryParam("amount-in-cents", amountInCents)
                .queryParam("reference", referencia)
                .queryParam("signature:integrity", integrity);
        if (esUrlRetornoPublica(urlRetorno)) {
            uri.queryParam("redirect-url", urlRetorno.trim());
        }
        return new IntencionPago(referencia, uri.build().encode().toUriString());
    }

    public String generarFirmaIntegridad(String referencia, long amountInCents, String currency) {
        return sha256Hex(referencia + amountInCents + currency.toUpperCase(Locale.ROOT) + props.integritySecret());
    }

    /**
     * Valida la firma oficial de eventos de Wompi:
     * SHA-256(valores de signature.properties en data + timestamp + eventsSecret).
     */
    public boolean verificarChecksumEvento(JsonNode root, String headerChecksum) {
        if (root == null || !root.has("data") || !root.has("signature") || !root.has("timestamp")) {
            return false;
        }
        JsonNode signature = root.get("signature");
        JsonNode properties = signature.get("properties");
        JsonNode checksumNode = signature.get("checksum");
        if (properties == null || !properties.isArray() || properties.isEmpty() || checksumNode == null) {
            return false;
        }
        String checksum = checksumNode.asText();
        if (isBlank(checksum)) {
            return false;
        }

        StringBuilder concat = new StringBuilder();
        JsonNode data = root.get("data");
        for (JsonNode prop : properties) {
            JsonNode value = resolverRuta(data, prop.asText());
            if (value == null || value.isMissingNode() || value.isNull()) {
                return false;
            }
            concat.append(value.asText());
        }
        concat.append(root.get("timestamp").asText());
        concat.append(props.eventsSecret());

        String esperado = sha256Hex(concat.toString());
        boolean coincideBody = equalsConstante(esperado, checksum.trim().toLowerCase(Locale.ROOT));
        if (!coincideBody) {
            return false;
        }
        if (!isBlank(headerChecksum)) {
            return equalsConstante(esperado, headerChecksum.trim().toLowerCase(Locale.ROOT));
        }
        return true;
    }

    public String firmarInterno(String referenciaExterna, String estadoExterno,
            BigDecimal monto, String moneda, long timestamp) {
        return sha256Hex(referenciaExterna + "|" + estadoExterno.toUpperCase(Locale.ROOT) + "|"
                + aCentavos(monto) + "|" + moneda.toUpperCase(Locale.ROOT) + "|" + timestamp + "|"
                + props.eventsSecret());
    }

    @Override
    public boolean verificarFirmaWebhook(String referenciaExterna, String estadoExterno,
            BigDecimal monto, String moneda, long timestamp, String firma) {
        if (isBlank(referenciaExterna) || isBlank(estadoExterno) || monto == null
                || isBlank(moneda) || isBlank(firma)) {
            return false;
        }
        String esperada = firmarInterno(referenciaExterna, estadoExterno, monto, moneda, timestamp);
        return equalsConstante(esperada, firma.trim().toLowerCase(Locale.ROOT));
    }

    @Override
    public boolean reembolsar(String referenciaExterna, BigDecimal monto) {
        return !isBlank(referenciaExterna) && monto != null && monto.signum() > 0;
    }

    /**
     * Wompi (CloudFront WAF) responde 403 al checkout si redirect-url apunta a localhost o a una
     * red privada; la app Capacitor reporta https://localhost/... Solo se envian URLs http(s) publicas.
     */
    static boolean esUrlRetornoPublica(String url) {
        if (isBlank(url)) {
            return false;
        }
        java.net.URI uri;
        try {
            uri = new java.net.URI(url.trim());
        } catch (java.net.URISyntaxException e) {
            return false;
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null
                || !("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))) {
            return false;
        }
        String h = host.toLowerCase(Locale.ROOT);
        if (h.equals("localhost") || h.endsWith(".localhost") || h.endsWith(".local")) {
            return false;
        }
        if (h.matches("[0-9.]+")) {
            return !(h.startsWith("127.") || h.startsWith("10.") || h.startsWith("192.168.")
                    || h.startsWith("169.254.") || h.startsWith("0.")
                    || h.matches("172\\.(1[6-9]|2[0-9]|3[01])\\..*"));
        }
        return !h.startsWith("[");
    }

    private static JsonNode resolverRuta(JsonNode nodo, String ruta) {
        if (nodo == null || isBlank(ruta)) {
            return null;
        }
        JsonNode actual = nodo;
        for (String segmento : ruta.split("\\.")) {
            if (actual == null) {
                return null;
            }
            actual = actual.get(segmento);
        }
        return actual;
    }

    private static long aCentavos(BigDecimal monto) {
        return monto.movePointRight(2).longValueExact();
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("No fue posible calcular SHA-256 para Wompi", e);
        }
    }

    private static boolean equalsConstante(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
