package com.sena.cold_day.core.modules.legal.infrastructure.api.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.sena.cold_day.core.modules.legal.domain.aggregates.DocumentoLegal;
import com.sena.cold_day.core.modules.legal.domain.repository.DocumentoLegalRepository;
import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;
import com.sena.cold_day.support.FkFixtures;

@SpringBootTest
@AutoConfigureMockMvc
class LegalControllerIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    DocumentoLegalRepository documentoLegalRepository;

    @Autowired
    JwtTokenIssuer tokenIssuer;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void documentosVigentesEsPublicoYEstadoRequiereAuth() throws Exception {
        DocumentoLegal terminos = documentoLegalRepository.guardar(DocumentoLegal.crear(
                TipoDocumentoLegal.TERMINOS_CONDICIONES,
                "1.0.0",
                "Terminos y Condiciones",
                "https://coldday.com.co/legal/terminos",
                "hash1234567890abcdef1234567890abcdef1234567890abcdef1234567890ab",
                true,
                Instant.now()));

        mockMvc.perform(get("/api/v1/legal/documentos-vigentes").param("rol", "CLIENTE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(terminos.getId().toString()))
                .andExpect(jsonPath("$[0].obligatorio").value(true));

        mockMvc.perform(get("/api/v1/legal/estado-consentimiento"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/legal/consentimientos")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void clienteConConsentimientoPendienteRecibe428YAlAceptarQuedaAlDia() throws Exception {
        DocumentoLegal terminos = documentoLegalRepository.guardar(DocumentoLegal.crear(
                TipoDocumentoLegal.TERMINOS_CONDICIONES,
                "2.0.0",
                "Terminos y Condiciones v2",
                "https://coldday.com.co/legal/terminos-v2",
                "hash2234567890abcdef1234567890abcdef1234567890abcdef1234567890ab",
                true,
                Instant.now()));

        FkFixtures fixtures = new FkFixtures(jdbc);
        long usuarioId = fixtures.usuario("CLIENTE");
        jdbc.update("INSERT INTO clientes (id, usuario_id, tipo, activo) VALUES (?, ?, 'B2C', true)",
                UUID.randomUUID(), usuarioId);

        String token = tokenIssuer.emitir(new UsuarioId(usuarioId), "Cliente", Set.of(Rol.CLIENTE), Rol.CLIENTE, 0).valor();

        mockMvc.perform(get("/api/v1/legal/estado-consentimiento")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alDia").value(false))
                .andExpect(jsonPath("$.documentosPendientes[0].id").value(terminos.getId().toString()));

        String otPayload = """
                {
                  "categoriaServicio": "REFRIGERACION",
                  "descripcionFalla": "No enfria",
                  "direccion": "Calle 10 # 5-20",
                  "latitud": 7.88,
                  "longitud": -72.50
                }
                """;
        mockMvc.perform(post("/api/v1/ot")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(otPayload))
                .andExpect(status().isPreconditionRequired())
                .andExpect(jsonPath("$.status").value(428))
                .andExpect(jsonPath("$.fieldErrors[0]").value("CONSENTIMIENTO_REQUERIDO"));

        String consentPayload = """
                {
                  "consentimientos": [
                    { "documentoLegalId": "%s", "aceptado": true }
                  ],
                  "dispositivoId": "android-test-1"
                }
                """.formatted(terminos.getId());
        mockMvc.perform(post("/api/v1/legal/consentimientos")
                .header("Authorization", "Bearer " + token)
                .header("User-Agent", "ColdDayTest/1.0")
                .contentType(MediaType.APPLICATION_JSON)
                .content(consentPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].documentoLegalId").value(terminos.getId().toString()))
                .andExpect(jsonPath("$[0].aceptado").value(true));

        mockMvc.perform(get("/api/v1/legal/estado-consentimiento")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alDia").value(true))
                .andExpect(jsonPath("$.documentosPendientes").isEmpty());
    }
}
