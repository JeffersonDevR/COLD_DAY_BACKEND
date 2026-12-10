package com.sena.cold_day.core.modules.tecnicos.infrastructure.api.controllers;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.sena.cold_day.core.modules.tecnicos.application.usecases.VerificarVigenciaDocumentalUseCase;
import com.sena.cold_day.core.modules.tecnicos.infrastructure.persistence.SpringDataDocumentoTecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.modules.usuarios.infrastructure.persistence.SpringDataUsuarioRepository;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class TecnicosApiIT {

    @Autowired MockMvc mockMvc;
    @Autowired TecnicoRepository repository;
    @Autowired SpringDataUsuarioRepository usuarioRepository;
    @Autowired SpringDataDocumentoTecnicoRepository documentoRepository;
    @Autowired JwtTokenIssuer tokenIssuer;
    @Autowired ObjectMapper objectMapper;
    @Autowired VerificarVigenciaDocumentalUseCase verificarVigencia;

    @BeforeEach
    @AfterEach
    void cleanup() {
        documentoRepository.deleteAll();
        repository.deleteAll();
        usuarioRepository.deleteAll();
    }

    @Test
    void createsListsUpdatesAndSoftDeletesTecnico() throws Exception {
        String payload = validPayload("123", "Ana");
        String body = mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estadoOperativo").value("FUERA_DE_SERVICIO"))
                .andExpect(jsonPath("$.estadoValidacion").value("PENDIENTE"))
                .andReturn().getResponse().getContentAsString();
        JsonNode created = objectMapper.readTree(body);
        String id = created.get("id").asText();

        // Public registration works; protected reads need a JWT.
        String adminToken = adminJwt();
        mockMvc.perform(get("/api/v1/tecnicos").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].numeroIdentificacion").value("123"))
                .andExpect(jsonPath("$[0].nombre").value("Ana"));

        String updated = validPayload("123", "Ana Maria");
        mockMvc.perform(put("/api/v1/tecnicos/" + id).header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(updated))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value("Ana Maria"));

        mockMvc.perform(delete("/api/v1/tecnicos/" + id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/tecnicos/" + id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsDuplicateCorreoWith409() throws Exception {
        mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                .content(validPayload("123", "Ana"))).andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                .content(validPayload("456", "Ana"))).andExpect(status().isConflict());
    }

    @Test
    void rejectsInvalidAndUnknownRequests() throws Exception {
        mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors").isNotEmpty());
        // Own-UUID identity (design D12): an unknown but well-formed UUID path
        // variable resolves to 404 (a non-UUID segment is a 400 binding error).
        mockMvc.perform(get("/api/v1/tecnicos/" + UUID.randomUUID()).header("Authorization", "Bearer " + adminJwt()))
                .andExpect(status().isNotFound());
    }

    @Test
    void resolvesPersistedUuidPathVariableOnGet() throws Exception {
        String body = mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                .content(validPayload("321", "Ana"))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = objectMapper.readTree(body).get("id").asText();

        mockMvc.perform(get("/api/v1/tecnicos/" + id).header("Authorization", "Bearer " + adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.nombre").value("Ana"))
                .andExpect(jsonPath("$.numeroIdentificacion").value("321"));
    }

    @Test
    void tecnicoObtieneSuPropioPerfilEnMe() throws Exception {
        String body = mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                .content(validPayload("ME-1", "Ana"))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode created = objectMapper.readTree(body);

        // The TECNICO role resolves its own profile from the principal's JWT.
        mockMvc.perform(get("/api/v1/tecnicos/me").header("Authorization", "Bearer " + tecnicoJwt(created)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(created.get("id").asText()))
                .andExpect(jsonPath("$.nombre").value("Ana"))
                .andExpect(jsonPath("$.numeroIdentificacion").value("ME-1"));
    }

    @Test
    void mePerfilRequiereAutenticacion() throws Exception {
        mockMvc.perform(get("/api/v1/tecnicos/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void mePerfilRechazaAUnAdministradorSinPerfilDeTecnico() throws Exception {
        // /me es TECNICO-only: un administrador no tiene perfil de tecnico.
        mockMvc.perform(get("/api/v1/tecnicos/me").header("Authorization", "Bearer " + adminJwt()))
                .andExpect(status().isForbidden());
    }

    @Test
    void tecnicoActualizaSusEspecialidadesEnMePerfil() throws Exception {
        String body = mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                .content(validPayload("PERFIL-1", "Ana"))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode created = objectMapper.readTree(body);

        mockMvc.perform(put("/api/v1/tecnicos/me/perfil").header("Authorization", "Bearer " + tecnicoJwt(created))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoriasServicio\":[\"ELECTRICIDAD\",\"AIRE_ACONDICIONADO\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoriasServicio",
                        containsInAnyOrder("ELECTRICIDAD", "AIRE_ACONDICIONADO")));
    }

    @Test
    void mePerfilRechazaUnaListaVaciaDeEspecialidades() throws Exception {
        String body = mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                .content(validPayload("PERFIL-2", "Ana"))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode created = objectMapper.readTree(body);

        mockMvc.perform(put("/api/v1/tecnicos/me/perfil").header("Authorization", "Bearer " + tecnicoJwt(created))
                .contentType(MediaType.APPLICATION_JSON).content("{\"categoriasServicio\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors").isNotEmpty());
    }

    @Test
    void mePerfilRechazaAUnPrincipalSinRolTecnico() throws Exception {
        mockMvc.perform(put("/api/v1/tecnicos/me/perfil").header("Authorization", "Bearer " + adminJwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoriasServicio\":[\"ELECTRICIDAD\"]}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void validationGateBlocksOperativeChangesUntilAdminApproves() throws Exception {
        String body = mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                .content(validPayload("123", "Ana"))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode created = objectMapper.readTree(body);
        String id = created.get("id").asText();
        String adminToken = adminJwt();
        // The operational switch is owner-only, so the technician authenticates
        // as themselves: the 403s below must come from the validation gate, not
        // from an authorization denial.
        String tecnicoToken = tecnicoJwt(created);

        // Not yet approved: operational change is forbidden (403, business rule)
        mockMvc.perform(put("/api/v1/tecnicos/me/estado").header("Authorization", "Bearer " + tecnicoToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"estadoOperativo\":\"DISPONIBLE\"}"))
                .andExpect(status().isForbidden());

        // RECHAZAR works without documents and forces FUERA_DE_SERVICIO
        mockMvc.perform(patch("/api/v1/tecnicos/" + id + "/validacion")
                .header("Authorization", "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"accion\":\"RECHAZAR\",\"motivo\":\"Docs vencidos\"}")).andExpect(status().isNoContent());
        mockMvc.perform(put("/api/v1/tecnicos/me/estado").header("Authorization", "Bearer " + tecnicoToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"estadoOperativo\":\"DISPONIBLE\"}"))
                .andExpect(status().isForbidden());

        // Register a vigente document and approve
        mockMvc.perform(post("/api/v1/tecnicos/" + id + "/documentos")
                .header("Authorization", "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"Cedula\",\"fechaExpedicion\":\"2024-01-01\",\"fechaVencimiento\":\"2030-01-01\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/api/v1/tecnicos/" + id + "/validacion")
                .header("Authorization", "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"accion\":\"APROBAR\"}")).andExpect(status().isNoContent());

        // Now the operational switch works
        mockMvc.perform(put("/api/v1/tecnicos/me/estado").header("Authorization", "Bearer " + tecnicoToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"estadoOperativo\":\"DISPONIBLE\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estadoOperativo").value("DISPONIBLE"))
                .andExpect(jsonPath("$.estadoValidacion").value("APROBADO"));
    }

    @Test
    void suspendsAnApprovedTechnicianWhenADocumentExpires() throws Exception {
        String body = mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                .content(validPayload("789", "Ana"))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = objectMapper.readTree(body).get("id").asText();
        String adminToken = adminJwt();

        mockMvc.perform(post("/api/v1/tecnicos/" + id + "/documentos")
                .header("Authorization", "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"Cedula\",\"fechaExpedicion\":\"2024-01-01\",\"fechaVencimiento\":\"2029-01-01\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/api/v1/tecnicos/" + id + "/validacion")
                .header("Authorization", "Bearer " + adminToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"accion\":\"APROBAR\"}")).andExpect(status().isNoContent());

        // The daily vigencia sweep runs with a fixed "today" past the expiry date.
        verificarVigencia.ejecutar(java.time.LocalDate.of(2030, 1, 1));

        mockMvc.perform(get("/api/v1/tecnicos/" + id).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoValidacion").value("SUSPENDIDO"))
                .andExpect(jsonPath("$.estadoOperativo").value("FUERA_DE_SERVICIO"));
    }

    @Test
    void approvedTechnicianCanToggleOccupied() throws Exception {
        String tecnicoToken = registrarYAprobar("OCUPADO-1", "Ana");

        mockMvc.perform(put("/api/v1/tecnicos/me/estado").header("Authorization", "Bearer " + tecnicoToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"estadoOperativo\":\"OCUPADO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoOperativo").value("OCUPADO"))
                .andExpect(jsonPath("$.estadoValidacion").value("APROBADO"));
    }

    @Test
    void approvedTechnicianCanToggleOutOfService() throws Exception {
        String tecnicoToken = registrarYAprobar("FUERA-1", "Ana");

        mockMvc.perform(put("/api/v1/tecnicos/me/estado").header("Authorization", "Bearer " + tecnicoToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"estadoOperativo\":\"FUERA_DE_SERVICIO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoOperativo").value("FUERA_DE_SERVICIO"))
                .andExpect(jsonPath("$.estadoValidacion").value("APROBADO"));
    }

    @Test
    void pendingTechnicianCannotToggleOccupiedEither() throws Exception {
        String body = mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                .content(validPayload("PENDIENTE-1", "Ana"))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode created = objectMapper.readTree(body);

        // The owner is blocked by the validation gate (TecnicoNoValidado), not by
        // an authorization denial: authenticating as the technician themselves
        // proves the 403 comes from the business rule.
        mockMvc.perform(put("/api/v1/tecnicos/me/estado")
                .header("Authorization", "Bearer " + tecnicoJwt(created))
                .contentType(MediaType.APPLICATION_JSON).content("{\"estadoOperativo\":\"OCUPADO\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void cambiarEspecialidadesDevuelveAlTecnicoAprobadoARevision() throws Exception {
        String tecnicoToken = registrarYAprobar("REVAL-1", "Ana");

        mockMvc.perform(put("/api/v1/tecnicos/me/perfil").header("Authorization", "Bearer " + tecnicoToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"categoriasServicio\":[\"ELECTRICIDAD\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoValidacion").value("PENDIENTE"))
                .andExpect(jsonPath("$.estadoOperativo").value("FUERA_DE_SERVICIO"));
    }

    @Test
    void guardarElMismoPerfilNoQuitaLaAprobacion() throws Exception {
        String tecnicoToken = registrarYAprobar("REVAL-2", "Ana");

        mockMvc.perform(put("/api/v1/tecnicos/me/perfil").header("Authorization", "Bearer " + tecnicoToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoriasServicio\":[\"REFRIGERACION\"],\"numeroIdentificacion\":\"REVAL-2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoValidacion").value("APROBADO"));
    }

    @Test
    void cambiarCertificacionesPorIdDevuelveAlTecnicoARevision() throws Exception {
        String tecnicoToken = registrarYAprobar("REVAL-3", "Ana");
        String id = objectMapper.readTree(mockMvc.perform(get("/api/v1/tecnicos/me")
                .header("Authorization", "Bearer " + tecnicoToken)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("id").asText();
        String conCertificacion = validPayload("REVAL-3", "Ana").replace("\"aceptaHabeasData\":true",
                "\"certificaciones\":[{\"nombre\":\"Alturas\",\"institucion\":\"SENA\","
                        + "\"fechaObtencion\":\"2025-01-01\",\"fechaVencimiento\":\"2030-01-01\"}],"
                        + "\"aceptaHabeasData\":true");

        mockMvc.perform(put("/api/v1/tecnicos/" + id).header("Authorization", "Bearer " + tecnicoToken)
                .contentType(MediaType.APPLICATION_JSON).content(conCertificacion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoValidacion").value("PENDIENTE"))
                .andExpect(jsonPath("$.estadoOperativo").value("FUERA_DE_SERVICIO"));
    }

    @Test
    void unTecnicoConUnaOrdenEnCursoNoPuedeCambiarSuPerfil() throws Exception {
        String tecnicoToken = registrarYAprobar("REVAL-4", "Ana");
        mockMvc.perform(put("/api/v1/tecnicos/me/estado").header("Authorization", "Bearer " + tecnicoToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"estadoOperativo\":\"OCUPADO\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/tecnicos/me/perfil").header("Authorization", "Bearer " + tecnicoToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"categoriasServicio\":[\"ELECTRICIDAD\"]}"))
                .andExpect(status().isConflict());
    }

    /** Registers a technician, approves them, and returns their own JWT. */
    private String registrarYAprobar(String numeroIdentificacion, String nombre) throws Exception {
        String body = mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                .content(validPayload(numeroIdentificacion, nombre))).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode created = objectMapper.readTree(body);
        String id = created.get("id").asText();
        String adminToken = adminJwt();
        mockMvc.perform(post("/api/v1/tecnicos/" + id + "/documentos").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"Cedula\",\"fechaExpedicion\":\"2024-01-01\",\"fechaVencimiento\":\"2030-01-01\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/api/v1/tecnicos/" + id + "/validacion").header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"accion\":\"APROBAR\"}"))
                .andExpect(status().isNoContent());
        return tecnicoJwt(created);
    }

    private String adminJwt() {
        return tokenIssuer.emitir(new UsuarioId(999L), Rol.ADMINISTRADOR, 0).valor();
    }

    /** JWT of the technician that owns the profile returned by the API. */
    private String tecnicoJwt(JsonNode created) {
        return tokenIssuer.emitir(new UsuarioId(created.get("usuarioId").asLong()), Rol.TECNICO, 0).valor();
    }

    private String validPayload(String numeroIdentificacion, String nombre) {
        return ("{\"numeroIdentificacion\":\"%s\",\"nombre\":\"%s\",\"correo\":\"ana@example.com\","
                + "\"password\":\"secreto123\",\"telefono\":\"3001234567\","
                + "\"categoriasServicio\":[\"REFRIGERACION\"],\"aceptaHabeasData\":true}")
                .formatted(numeroIdentificacion, nombre);
    }
}
