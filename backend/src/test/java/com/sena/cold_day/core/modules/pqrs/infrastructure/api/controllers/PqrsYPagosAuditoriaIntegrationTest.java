package com.sena.cold_day.core.modules.pqrs.infrastructure.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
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

import com.sena.cold_day.core.modules.pagos.infrastructure.gateway.SimuladorPasarelaPagoAdapter;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;
import com.sena.cold_day.support.FkFixtures;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.pagos.proveedor=simulado")
class PqrsYPagosAuditoriaIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtTokenIssuer tokenIssuer;

    @Autowired
    SimuladorPasarelaPagoAdapter simulador;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void pqrsPublicaRadicaYConsultaPorRadicado() throws Exception {
        String body = """
                {
                  "tipo": "RECLAMO",
                  "descripcion": "Cobro duplicado en visita tecnica"
                }
                """;
        MvcResult creada = mockMvc.perform(post("/api/v1/pqrs")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numeroRadicado").isNotEmpty())
                .andExpect(jsonPath("$.estado").value("ABIERTA"))
                .andExpect(jsonPath("$.fechaLimiteRespuestaUtc").isNotEmpty())
                .andReturn();

        JsonNode json = objectMapper.readTree(creada.getResponse().getContentAsString());
        String radicado = json.get("numeroRadicado").asText();
        assertThat(radicado).matches("PQRS-\\d{4}-\\d{6}");

        mockMvc.perform(get("/api/v1/pqrs/" + radicado))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.numeroRadicado").value(radicado))
                .andExpect(jsonPath("$.tipo").value("RECLAMO"));

        mockMvc.perform(get("/api/v1/pqrs/PQRS-2026-000000"))
                .andExpect(status().isNotFound());
    }

    @Test
    void pagosExponeDesgloseYGuardaAuditoriaDeWebhook() throws Exception {
        FkFixtures fixtures = new FkFixtures(jdbc);
        long usuarioId = fixtures.usuario("CLIENTE");
        UUID clienteId = UUID.randomUUID();
        UUID otId = UUID.randomUUID();
        jdbc.update("INSERT INTO clientes (id, usuario_id, tipo, activo) VALUES (?, ?, 'B2C', true)",
                clienteId, usuarioId);
        jdbc.update("INSERT INTO ot (id, cliente_id, estado, auxiliares_requeridos, version, tarifa_visita) VALUES (?, ?, 'SOLICITADA', 0, 0, 55000.00)",
                otId, clienteId);

        String token = tokenIssuer.emitir(new UsuarioId(usuarioId), "Cliente", Set.of(Rol.CLIENTE), Rol.CLIENTE, 0).valor();

        String iniciarBody = """
                {
                  "otId": "%s",
                  "tipo": "VISITA",
                  "monto": 55000.00,
                  "idempotencyKey": "idem-%s"
                }
                """.formatted(otId, UUID.randomUUID());

        MvcResult iniciado = mockMvc.perform(post("/api/v1/pagos/iniciar")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(iniciarBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorBase").value(55000.00))
                .andExpect(jsonPath("$.valorImpuestos").value(0))
                .andExpect(jsonPath("$.valorComisionPlataforma").value(0))
                .andExpect(jsonPath("$.valorTotal").value(55000.00))
                .andReturn();

        JsonNode pagoJson = objectMapper.readTree(iniciado.getResponse().getContentAsString());
        String referencia = pagoJson.get("referenciaExterna").asText();
        long ts = Instant.now().getEpochSecond();
        String firma = simulador.firmar(referencia, "APPROVED", new BigDecimal("55000.00"), "COP", ts);

        String webhookBody = """
                {
                  "referenciaExterna": "%s",
                  "estado": "APPROVED",
                  "monto": 55000.00,
                  "moneda": "COP",
                  "timestamp": %d,
                  "firma": "%s"
                }
                """.formatted(referencia, ts, firma);

        mockMvc.perform(post("/api/v1/pagos/webhook")
                .header("X-Signature", "sig-header-test")
                .contentType(MediaType.APPLICATION_JSON)
                .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("APROBADO"));

        Map<String, Object> pagoRow = jdbc.queryForMap("""
                SELECT webhook_payload_crudo, webhook_headers_firma,
                       webhook_referencia_pasarela, webhook_fecha_recepcion_utc
                FROM pago
                WHERE referencia_externa = ?
                """, referencia);
        assertThat((String) pagoRow.get("webhook_payload_crudo")).contains(referencia).contains("APPROVED");
        assertThat((String) pagoRow.get("webhook_headers_firma")).contains("X-Signature=sig-header-test");
        assertThat(pagoRow.get("webhook_referencia_pasarela")).isEqualTo(referencia);
        assertThat(pagoRow.get("webhook_fecha_recepcion_utc")).isNotNull();
    }
}
