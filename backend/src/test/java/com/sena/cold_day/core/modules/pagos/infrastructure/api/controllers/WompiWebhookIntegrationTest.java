package com.sena.cold_day.core.modules.pagos.infrastructure.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;
import com.sena.cold_day.support.FkFixtures;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.pagos.proveedor=wompi",
        "app.pagos.wompi.public-key=pub_test_wompi_it",
        "app.pagos.wompi.integrity-secret=test_integrity_secret_it",
        "app.pagos.wompi.events-secret=test_events_secret_it"
})
class WompiWebhookIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtTokenIssuer tokenIssuer;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void iniciaPagoWompiYConfirmaConWebhookValidoYRechazaInvalido() throws Exception {
        FkFixtures fixtures = new FkFixtures(jdbc);
        long usuarioId = fixtures.usuario("CLIENTE");
        UUID clienteId = UUID.randomUUID();
        UUID otId = UUID.randomUUID();
        jdbc.update("INSERT INTO clientes (id, usuario_id, tipo, activo) VALUES (?, ?, 'B2C', true)",
                clienteId, usuarioId);
        jdbc.update("INSERT INTO ot (id, cliente_id, estado, latitud, longitud, radio_km, auxiliares_requeridos, version, tarifa_visita) VALUES (?, ?, 'ASIGNADA', 7.89, -72.50, 10.0, 0, 0, 60000.00)",
                otId, clienteId);

        String token = tokenIssuer.emitir(new UsuarioId(usuarioId), "Cliente", Set.of(Rol.CLIENTE), Rol.CLIENTE, 0).valor();

        String iniciarBody = """
                {
                  "otId": "%s",
                  "tipo": "VISITA",
                  "monto": 1.00,
                  "idempotencyKey": "wompi-%s",
                  "urlRetorno": "https://app.coldday.co/pagos/retorno"
                }
                """.formatted(otId, UUID.randomUUID());

        MvcResult iniciado = mockMvc.perform(post("/api/v1/pagos/iniciar")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(iniciarBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pasarela").value("WOMPI"))
                .andExpect(jsonPath("$.checkoutUrl").isNotEmpty())
                .andReturn();

        JsonNode pagoJson = objectMapper.readTree(iniciado.getResponse().getContentAsString());
        String referencia = pagoJson.get("referenciaExterna").asText();
        String checkoutUrl = pagoJson.get("checkoutUrl").asText();
        assertThat(checkoutUrl).startsWith("https://checkout.wompi.co/p/?")
                .contains("public-key=pub_test_wompi_it")
                .contains("amount-in-cents=6000000")
                .contains("signature:integrity=");

        String eventoInvalido = """
                {
                  "event": "transaction.updated",
                  "data": {
                    "transaction": {
                      "id": "wtx-1",
                      "status": "APPROVED",
                      "amount_in_cents": 6000000,
                      "reference": "%s",
                      "currency": "COP"
                    }
                  },
                  "signature": {
                    "properties": ["transaction.id", "transaction.status", "transaction.amount_in_cents"],
                    "checksum": "firma-falsa"
                  },
                  "timestamp": 1700000100
                }
                """.formatted(referencia);

        mockMvc.perform(post("/api/v1/pagos/webhook/wompi")
                .contentType(MediaType.APPLICATION_JSON)
                .content(eventoInvalido))
                .andExpect(status().isUnauthorized());

        String checksumValido = sha256("wtx-1APPROVED60000001700000100test_events_secret_it");
        String eventoValido = eventoInvalido.replace("firma-falsa", checksumValido);

        mockMvc.perform(post("/api/v1/pagos/webhook/wompi")
                .header("X-Event-Checksum", checksumValido)
                .contentType(MediaType.APPLICATION_JSON)
                .content(eventoValido))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADO"));

        Map<String, Object> pagoRow = jdbc.queryForMap("""
                SELECT estado, webhook_payload_crudo, webhook_headers_firma, webhook_referencia_pasarela
                FROM pago
                WHERE referencia_externa = ?
                """, referencia);
        assertThat(pagoRow.get("estado")).isEqualTo("APROBADO");
        assertThat((String) pagoRow.get("webhook_payload_crudo")).contains("wtx-1").contains(referencia);
        assertThat((String) pagoRow.get("webhook_headers_firma")).contains("X-Event-Checksum=" + checksumValido);
        assertThat(pagoRow.get("webhook_referencia_pasarela")).isEqualTo(referencia);

        Object visitaPagadaEn = jdbc.queryForObject(
                "SELECT visita_pagada_en FROM ot WHERE id = ?", Object.class, otId);
        assertThat(visitaPagadaEn).isNotNull();
    }

    private static String sha256(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
    }
}
