package com.sena.cold_day.core.modules.pagos.infrastructure.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.services.PasarelaPagoPort.IntencionPago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class WompiPasarelaPagoAdapterTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void fallaAlArrancarSiFaltanClavesObligatorias() {
        WompiProperties vacias = new WompiProperties("", "", "", "", null, null);
        assertThatThrownBy(() -> new WompiPasarelaPagoAdapter(vacias))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void creaIntencionConCheckoutUrlYFirmaDeIntegridadValida() throws Exception {
        WompiProperties props = new WompiProperties(
                "pub_test_123", "", "test_integrity_abc", "test_events_xyz", null, null);
        WompiPasarelaPagoAdapter adapter = new WompiPasarelaPagoAdapter(props);

        Pago pago = Pago.iniciar(UUID.randomUUID(), TipoPago.VISITA, "WOMPI",
                "idem-1", new BigDecimal("55000.00"), Instant.parse("2026-12-17T10:00:00Z"));
        IntencionPago intencion = adapter.crearIntencion(pago, "https://app.coldday.co/retorno");

        String refEsperada = "CD-" + pago.getId().valor();
        String firmaEsperada = sha256(refEsperada + "5500000COPtest_integrity_abc");

        assertThat(intencion.referenciaExterna()).isEqualTo(refEsperada);
        assertThat(intencion.checkoutUrl())
                .startsWith("https://checkout.wompi.co/p/?")
                .contains("public-key=pub_test_123")
                .contains("currency=COP")
                .contains("amount-in-cents=5500000")
                .contains("reference=" + refEsperada)
                .contains("signature:integrity=" + firmaEsperada)
                .contains("redirect-url=https://app.coldday.co/retorno");
    }

    @Test
    void omiteRedirectUrlLocalONoPublicaPorqueWompiResponde403() {
        WompiProperties props = new WompiProperties(
                "pub_test_123", "", "test_integrity_abc", "test_events_xyz", null, null);
        WompiPasarelaPagoAdapter adapter = new WompiPasarelaPagoAdapter(props);

        for (String url : new String[] {
                "https://localhost/tabs/ot/1",
                "http://localhost:4200/ot",
                "http://127.0.0.1:8100/",
                "http://192.168.1.20:4200/",
                "http://10.0.2.2/",
                "capacitor://localhost/ot",
                "no es una url" }) {
            Pago pago = Pago.iniciar(UUID.randomUUID(), TipoPago.VISITA, "WOMPI",
                    "idem-" + url, new BigDecimal("1000.00"), Instant.parse("2026-12-17T10:00:00Z"));
            assertThat(adapter.crearIntencion(pago, url).checkoutUrl())
                    .as(url)
                    .doesNotContain("redirect-url");
        }
    }

    @Test
    void verificaChecksumDeEventoWompiYRechazaManipulacion() throws Exception {
        WompiProperties props = new WompiProperties(
                "pub_test_123", "", "test_integrity_abc", "test_events_xyz", null, null);
        WompiPasarelaPagoAdapter adapter = new WompiPasarelaPagoAdapter(props);

        String checksum = sha256("tx-99APPROVED55000001700000000test_events_xyz");
        String json = """
                {
                  "event": "transaction.updated",
                  "data": {
                    "transaction": {
                      "id": "tx-99",
                      "status": "APPROVED",
                      "amount_in_cents": 5500000,
                      "reference": "CD-123",
                      "currency": "COP"
                    }
                  },
                  "signature": {
                    "properties": ["transaction.id", "transaction.status", "transaction.amount_in_cents"],
                    "checksum": "%s"
                  },
                  "timestamp": 1700000000
                }
                """.formatted(checksum);

        JsonNode root = MAPPER.readTree(json);
        assertThat(adapter.verificarChecksumEvento(root, checksum)).isTrue();
        assertThat(adapter.verificarChecksumEvento(root, "checksum-invalido")).isFalse();
    }

    private static String sha256(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
    }
}
