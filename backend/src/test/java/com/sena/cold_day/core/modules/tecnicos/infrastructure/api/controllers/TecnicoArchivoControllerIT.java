package com.sena.cold_day.core.modules.tecnicos.infrastructure.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.infrastructure.persistence.SpringDataDocumentoTecnicoRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.modules.usuarios.infrastructure.persistence.SpringDataUsuarioRepository;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;
import com.sena.cold_day.support.AlmacenArchivosEnMemoria;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class TecnicoArchivoControllerIT {

    private static final byte[] PDF = com.sena.cold_day.core.shared.infrastructure.storage.ArchivosDePrueba.pdf();

    @Autowired MockMvc mockMvc;
    @Autowired TecnicoRepository repository;
    @Autowired SpringDataUsuarioRepository usuarioRepository;
    @Autowired SpringDataDocumentoTecnicoRepository documentoRepository;
    @Autowired JwtTokenIssuer tokenIssuer;
    @Autowired ObjectMapper objectMapper;
    @Autowired AlmacenArchivosEnMemoria almacen;

    @BeforeEach
    @AfterEach
    void limpiar() {
        almacen.reiniciar();
        documentoRepository.deleteAll();
        repository.deleteAll();
        usuarioRepository.deleteAll();
    }

    /** Tecnico registrado con un documento declarado; devuelve [tecnicoId, usuarioId, docId]. */
    private String[] tecnicoConDocumento(String identificacion, String correo) throws Exception {
        String body = mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                .content(("{\"numeroIdentificacion\":\"%s\",\"nombre\":\"Ana\",\"correo\":\"%s\","
                        + "\"password\":\"secreto123\",\"telefono\":\"3001234567\","
                        + "\"categoriasServicio\":[\"REFRIGERACION\"],\"aceptaHabeasData\":true}")
                        .formatted(identificacion, correo)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        JsonNode t = objectMapper.readTree(body);
        String doc = mockMvc.perform(post("/api/v1/tecnicos/" + t.get("id").asText() + "/documentos")
                .header("Authorization", "Bearer " + admin()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"Cedula\",\"fechaExpedicion\":\"2024-01-01\",\"fechaVencimiento\":\"2030-01-01\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new String[] { t.get("id").asText(), t.get("usuarioId").asText(),
                objectMapper.readTree(doc).get("id").asText() };
    }

    private String admin() {
        return tokenIssuer.emitir(new UsuarioId(999L), Rol.ADMINISTRADOR, 0).valor();
    }

    private String tecnico(String[] t) {
        return tokenIssuer.emitir(new UsuarioId(Long.parseLong(t[1])), Rol.TECNICO, 0).valor();
    }

    private String rrhh() {
        return tokenIssuer.emitir(new UsuarioId(998L), Rol.RECURSOS_HUMANOS, 0).valor();
    }

    private static MockMultipartFile pdf() {
        return new MockMultipartFile("archivo", "cedula.pdf", "application/pdf", PDF);
    }

    private String subir(String[] t, String token) throws Exception {
        return mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo").file(pdf())
                .header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void subirRequiereSesionYRolTecnico() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");
        mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo").file(pdf()))
                .andExpect(status().isUnauthorized());
        String cliente = tokenIssuer.emitir(new UsuarioId(997L), Rol.CLIENTE, 0).valor();
        mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo").file(pdf())
                .header("Authorization", "Bearer " + cliente)).andExpect(status().isForbidden());
        assertThat(almacen.objetos()).isEmpty();
    }

    @Test
    void tecnicoSubeSuArchivoYLaRespuestaNoExponeLaClave() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");

        String json = subir(t, tecnico(t));

        assertThat(objectMapper.readTree(json).get("tieneArchivo").asBoolean()).isTrue();
        assertThat(json).doesNotContain("documentos/tecnicos").doesNotContain("clave");
        assertThat(almacen.objetos().keySet()).hasSize(1)
                .allMatch(k -> k.startsWith("documentos/tecnicos/" + t[0] + "/") && k.endsWith(".pdf"));
        mockMvc.perform(get("/api/v1/tecnicos/me/documentos").header("Authorization", "Bearer " + tecnico(t)))
                .andExpect(jsonPath("$[0].tieneArchivo").value(true));
    }

    @Test
    void reemplazaMientrasLaCuentaNoEsteAprobada() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");
        subir(t, tecnico(t));
        subir(t, tecnico(t));
        assertThat(almacen.objetos()).hasSize(2);
    }

    @Test
    void noReemplazaConLaCuentaAprobadaPeroSiAdjuntaSiNoTeniaArchivo() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");
        mockMvc.perform(patch("/api/v1/tecnicos/" + t[0] + "/validacion").header("Authorization", "Bearer " + admin())
                .contentType(MediaType.APPLICATION_JSON).content("{\"accion\":\"APROBAR\"}"))
                .andExpect(status().isNoContent());

        subir(t, tecnico(t)); // sin archivo previo: permitido aunque la cuenta este aprobada
        mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo").file(pdf())
                .header("Authorization", "Bearer " + tecnico(t))).andExpect(status().isConflict());
        assertThat(almacen.objetos()).hasSize(1);
    }

    @Test
    void documentoDeOtroTecnicoONoExistenteNoSubeNada() throws Exception {
        String[] a = tecnicoConDocumento("111", "a@example.com");
        String[] b = tecnicoConDocumento("222", "b@example.com");

        mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/" + a[2] + "/archivo").file(pdf())
                .header("Authorization", "Bearer " + tecnico(b))).andExpect(status().isNotFound());
        mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/987654/archivo").file(pdf())
                .header("Authorization", "Bearer " + tecnico(b))).andExpect(status().isNotFound());
        assertThat(almacen.objetos()).isEmpty();
    }

    @Test
    void rechazaSinParteArchivoYArchivosInvalidos() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");
        String token = tecnico(t);
        mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo")
                .header("Authorization", "Bearer " + token)).andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo")
                .file(new MockMultipartFile("archivo", "x.pdf", "application/pdf", new byte[0]))
                .header("Authorization", "Bearer " + token)).andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo")
                .file(new MockMultipartFile("archivo", "x.pdf", "application/pdf", "MZ-ejecutable".getBytes()))
                .header("Authorization", "Bearer " + token)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Solo se aceptan archivos JPG, PNG o PDF"));
        assertThat(almacen.objetos()).isEmpty();
    }

    @Test
    void sinBucketConfiguradoResponde503() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");
        almacen.disponible(false);
        mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo").file(pdf())
                .header("Authorization", "Bearer " + tecnico(t))).andExpect(status().isServiceUnavailable());
    }

    @Test
    void recursosHumanosObtieneUnEnlaceQueVenceEnCincoMinutos() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");
        subir(t, tecnico(t));

        String json = mockMvc.perform(get("/api/v1/tecnicos/" + t[0] + "/documentos/" + t[2] + "/archivo")
                .header("Authorization", "Bearer " + rrhh())).andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn().getResponse().getContentAsString();

        JsonNode enlace = objectMapper.readTree(json);
        assertThat(enlace.get("url").asText()).contains("X-Amz-Expires=300");
        assertThat(enlace.get("venceEn").asText()).isNotBlank();
    }

    @Test
    void consultaRequiereSesionYPermisoYResponde404SinArchivo() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");
        String ruta = "/api/v1/tecnicos/" + t[0] + "/documentos/" + t[2] + "/archivo";
        mockMvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(ruta).header("Authorization", "Bearer " + tecnico(t))).andExpect(status().isForbidden());
        mockMvc.perform(get(ruta).header("Authorization", "Bearer " + rrhh())).andExpect(status().isNotFound());
    }

    @Test
    void usuarioTecnicoSinPerfilActivoResponde404() throws Exception {
        String sinPerfil = tokenIssuer.emitir(new UsuarioId(424242L), Rol.TECNICO, 0).valor();
        mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/1/archivo").file(pdf())
                .header("Authorization", "Bearer " + sinPerfil)).andExpect(status().isNotFound());
        assertThat(almacen.objetos()).isEmpty();
    }

    @Test
    void falloDelBucketResponde502SinDetalleDelSdk() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");
        almacen.fallando(true);
        String cuerpo = mockMvc.perform(multipart("/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo").file(pdf())
                .header("Authorization", "Bearer " + tecnico(t))).andExpect(status().isBadGateway())
                .andReturn().getResponse().getContentAsString();
        assertThat(cuerpo).doesNotContain("detalle-sdk");

        almacen.fallando(false);
        subir(t, tecnico(t));
        almacen.fallando(true);
        String cuerpoLectura = mockMvc.perform(get("/api/v1/tecnicos/" + t[0] + "/documentos/" + t[2] + "/archivo")
                .header("Authorization", "Bearer " + rrhh())).andExpect(status().isBadGateway())
                .andReturn().getResponse().getContentAsString();
        assertThat(cuerpoLectura).doesNotContain("detalle-sdk");
    }

    @Test
    void elTecnicoAbreSuPropioArchivoConUnEnlaceDeCincoMinutos() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");
        subir(t, tecnico(t));
        String ruta = "/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo";

        String json = mockMvc.perform(get(ruta).header("Authorization", "Bearer " + tecnico(t)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        JsonNode enlace = objectMapper.readTree(json);
        assertThat(enlace.get("url").asText()).contains("X-Amz-Expires=300");
        assertThat(enlace.get("venceEn").asText()).isNotBlank();
    }

    @Test
    void abrirElPropioArchivoRequiereSesionYRolTecnico() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");
        subir(t, tecnico(t));
        String ruta = "/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo";

        mockMvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        for (String token : new String[] { rrhh(), admin(),
                tokenIssuer.emitir(new UsuarioId(997L), Rol.CLIENTE, 0).valor() }) {
            mockMvc.perform(get(ruta).header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
        }
    }

    @Test
    void sinArchivoODeOtroTecnicoONoExistenteResponde404() throws Exception {
        String[] a = tecnicoConDocumento("111", "a@example.com");
        String[] b = tecnicoConDocumento("222", "b@example.com");
        subir(a, tecnico(a));

        // El documento de A sin archivo propio de B: 404, sin revelar que existe.
        mockMvc.perform(get("/api/v1/tecnicos/me/documentos/" + a[2] + "/archivo")
                .header("Authorization", "Bearer " + tecnico(b))).andExpect(status().isNotFound());
        // Un documento propio pero sin archivo.
        mockMvc.perform(get("/api/v1/tecnicos/me/documentos/" + b[2] + "/archivo")
                .header("Authorization", "Bearer " + tecnico(b))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/tecnicos/me/documentos/987654/archivo")
                .header("Authorization", "Bearer " + tecnico(b))).andExpect(status().isNotFound());
    }

    @Test
    void abrirElPropioArchivoSinPerfilActivoResponde404() throws Exception {
        String sinPerfil = tokenIssuer.emitir(new UsuarioId(424242L), Rol.TECNICO, 0).valor();
        mockMvc.perform(get("/api/v1/tecnicos/me/documentos/1/archivo").header("Authorization", "Bearer " + sinPerfil))
                .andExpect(status().isNotFound());
    }

    @Test
    void siElBucketFallaAbrirElPropioArchivoResponde502SinDetalleDelSdk() throws Exception {
        String[] t = tecnicoConDocumento("111", "a@example.com");
        subir(t, tecnico(t));
        almacen.fallando(true);

        String cuerpo = mockMvc.perform(get("/api/v1/tecnicos/me/documentos/" + t[2] + "/archivo")
                .header("Authorization", "Bearer " + tecnico(t))).andExpect(status().isBadGateway())
                .andReturn().getResponse().getContentAsString();

        assertThat(cuerpo).doesNotContain("detalle-sdk");
    }
}
