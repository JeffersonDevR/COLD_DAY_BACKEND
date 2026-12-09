package com.sena.cold_day.core.modules.proveedores.infrastructure.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.sena.cold_day.core.modules.proveedores.domain.aggregates.Proveedor;
import com.sena.cold_day.core.modules.proveedores.domain.repository.ProveedorRepository;
import com.sena.cold_day.core.modules.usuarios.domain.aggregates.Usuario;
import com.sena.cold_day.core.modules.usuarios.domain.services.PasswordEncoderPort;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.modules.usuarios.infrastructure.persistence.SpringDataUsuarioRepository;
import com.sena.cold_day.core.modules.usuarios.infrastructure.persistence.UsuarioJpaEntity;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;
import com.sena.cold_day.support.AlmacenArchivosEnMemoria;

import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ProveedorArchivoControllerIT {

    private static final byte[] PNG = com.sena.cold_day.core.shared.infrastructure.storage.ArchivosDePrueba.png();

    @Autowired MockMvc mockMvc;
    @Autowired JwtTokenIssuer tokenIssuer;
    @Autowired ProveedorRepository proveedores;
    @Autowired SpringDataUsuarioRepository usuarioRepository;
    @Autowired ObjectMapper objectMapper;
    @Autowired AlmacenArchivosEnMemoria almacen;

    @BeforeEach
    void limpiar() {
        almacen.reiniciar();
    }

    private Proveedor proveedor(String nit, String correo) {
        PasswordEncoderPort encoder = new PasswordEncoderPort() {
            public String encode(String password) {
                return "fake:" + password;
            }

            public boolean matches(String password, String hash) {
                return ("fake:" + password).equals(hash);
            }
        };
        Usuario usuario = Usuario.registrar("Proveedor", correo, "secreto", null, null, Rol.PROVEEDOR, true, encoder);
        Long usuarioId = usuarioRepository.save(UsuarioJpaEntity.fromDomain(usuario)).getId();
        return proveedores.save(Proveedor.crear(usuarioId, "Suministros " + nit, nit, "3105550001", null, null, Set.of()));
    }

    private String token(Proveedor p) {
        return tokenIssuer.emitir(new UsuarioId(p.getUsuarioId()), Rol.PROVEEDOR, 0).valor();
    }

    private String rol(long usuarioId, Rol rol) {
        return tokenIssuer.emitir(new UsuarioId(usuarioId), rol, 0).valor();
    }

    private long documento(Proveedor p) throws Exception {
        String json = mockMvc.perform(post("/api/v1/proveedores/me/documentos")
                .header("Authorization", "Bearer " + token(p)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"RUT\",\"fechaVencimiento\":\"2031-01-01\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(json).get("id").asLong();
    }

    private static MockMultipartFile png() {
        return new MockMultipartFile("archivo", "rut.png", "image/png", PNG);
    }

    private String subirRuta(long docId) {
        return "/api/v1/proveedores/me/documentos/" + docId + "/archivo";
    }

    @Test
    void subirRequiereSesionYRolProveedor() throws Exception {
        Proveedor p = proveedor("ARC-1", "arc1@example.com");
        long doc = documento(p);
        mockMvc.perform(multipart(subirRuta(doc)).file(png())).andExpect(status().isUnauthorized());
        for (Rol r : new Rol[] { Rol.TECNICO, Rol.CLIENTE, Rol.ADMINISTRADOR }) {
            mockMvc.perform(multipart(subirRuta(doc)).file(png()).header("Authorization", "Bearer " + rol(501L, r)))
                    .andExpect(status().isForbidden());
        }
        assertThat(almacen.objetos()).isEmpty();
    }

    @Test
    void proveedorSubeSuArchivoYNoSeExponeLaClave() throws Exception {
        Proveedor p = proveedor("ARC-2", "arc2@example.com");
        long doc = documento(p);

        String json = mockMvc.perform(multipart(subirRuta(doc)).file(png()).header("Authorization", "Bearer " + token(p)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tieneArchivo").value(true))
                .andReturn().getResponse().getContentAsString();

        assertThat(json).doesNotContain("documentos/proveedores").doesNotContain("clave");
        assertThat(almacen.objetos().keySet()).hasSize(1).allMatch(
                k -> k.startsWith("documentos/proveedores/" + p.getId().valor() + "/") && k.endsWith(".png"));
        mockMvc.perform(get("/api/v1/proveedores/me/documentos").header("Authorization", "Bearer " + token(p)))
                .andExpect(jsonPath("$[0].tieneArchivo").value(true));
    }

    @Test
    void reemplazaConCuentaPendienteYNoConCuentaAprobada() throws Exception {
        Proveedor p = proveedor("ARC-3", "arc3@example.com");
        long doc = documento(p);
        String t = "Bearer " + token(p);
        mockMvc.perform(multipart(subirRuta(doc)).file(png()).header("Authorization", t)).andExpect(status().isOk());
        mockMvc.perform(multipart(subirRuta(doc)).file(png()).header("Authorization", t)).andExpect(status().isOk());
        assertThat(almacen.objetos()).hasSize(2);

        mockMvc.perform(patch("/api/v1/proveedores/" + p.getId().valor() + "/validacion")
                .header("Authorization", "Bearer " + rol(999L, Rol.ADMINISTRADOR))
                .contentType(MediaType.APPLICATION_JSON).content("{\"accion\":\"APROBAR\"}"))
                .andExpect(status().isNoContent());
        mockMvc.perform(multipart(subirRuta(doc)).file(png()).header("Authorization", t))
                .andExpect(status().isConflict());
        assertThat(almacen.objetos()).hasSize(2);
    }

    @Test
    void documentoAjenoOInexistenteNoSubeNada() throws Exception {
        Proveedor a = proveedor("ARC-4", "arc4@example.com");
        Proveedor b = proveedor("ARC-5", "arc5@example.com");
        long docDeA = documento(a);

        mockMvc.perform(multipart(subirRuta(docDeA)).file(png()).header("Authorization", "Bearer " + token(b)))
                .andExpect(status().isNotFound());
        mockMvc.perform(multipart(subirRuta(987654)).file(png()).header("Authorization", "Bearer " + token(b)))
                .andExpect(status().isNotFound());
        assertThat(almacen.objetos()).isEmpty();
    }

    @Test
    void rechazaSinParteArchivoOArchivoInvalido() throws Exception {
        Proveedor p = proveedor("ARC-6", "arc6@example.com");
        long doc = documento(p);
        String t = "Bearer " + token(p);
        mockMvc.perform(multipart(subirRuta(doc)).header("Authorization", t)).andExpect(status().isBadRequest());
        mockMvc.perform(multipart(subirRuta(doc))
                .file(new MockMultipartFile("archivo", "x.png", "image/png", "MZ-exe".getBytes()))
                .header("Authorization", t)).andExpect(status().isBadRequest());
        assertThat(almacen.objetos()).isEmpty();
    }

    @Test
    void sinBucketConfiguradoResponde503() throws Exception {
        Proveedor p = proveedor("ARC-7", "arc7@example.com");
        long doc = documento(p);
        almacen.disponible(false);
        mockMvc.perform(multipart(subirRuta(doc)).file(png()).header("Authorization", "Bearer " + token(p)))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void quienValidaObtieneEnlaceYSinPermisoOSinArchivoFalla() throws Exception {
        Proveedor p = proveedor("ARC-8", "arc8@example.com");
        long doc = documento(p);
        String ruta = "/api/v1/proveedores/" + p.getId().valor() + "/documentos/" + doc + "/archivo";
        String rrhh = "Bearer " + rol(998L, Rol.RECURSOS_HUMANOS);

        mockMvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(ruta).header("Authorization", "Bearer " + token(p))).andExpect(status().isForbidden());
        mockMvc.perform(get(ruta).header("Authorization", rrhh)).andExpect(status().isNotFound());

        mockMvc.perform(multipart(subirRuta(doc)).file(png()).header("Authorization", "Bearer " + token(p)))
                .andExpect(status().isOk());
        mockMvc.perform(get(ruta).header("Authorization", rrhh)).andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.containsString("X-Amz-Expires=300")))
                .andExpect(jsonPath("$.venceEn").isNotEmpty());
    }

    @Test
    void usuarioProveedorSinPerfilResponde400() throws Exception {
        mockMvc.perform(multipart(subirRuta(1)).file(png())
                .header("Authorization", "Bearer " + rol(424242L, Rol.PROVEEDOR))).andExpect(status().isBadRequest());
        assertThat(almacen.objetos()).isEmpty();
    }

    @Test
    void falloDelBucketResponde502SinDetalleDelSdk() throws Exception {
        Proveedor p = proveedor("ARC-9", "arc9@example.com");
        long doc = documento(p);
        almacen.fallando(true);
        String cuerpo = mockMvc.perform(multipart(subirRuta(doc)).file(png())
                .header("Authorization", "Bearer " + token(p))).andExpect(status().isBadGateway())
                .andReturn().getResponse().getContentAsString();
        assertThat(cuerpo).doesNotContain("detalle-sdk");
    }

    @Test
    void elProveedorAbreSuPropioArchivoConUnEnlaceDeCincoMinutos() throws Exception {
        Proveedor p = proveedor("PROPIO-1", "propio1@example.com");
        long doc = documento(p);
        mockMvc.perform(multipart(subirRuta(doc)).file(png()).header("Authorization", "Bearer " + token(p)))
                .andExpect(status().isOk());

        mockMvc.perform(get(subirRuta(doc)).header("Authorization", "Bearer " + token(p)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.containsString("X-Amz-Expires=300")))
                .andExpect(jsonPath("$.venceEn").isNotEmpty());
    }

    @Test
    void abrirElPropioArchivoRequiereSesionYRolProveedor() throws Exception {
        Proveedor p = proveedor("PROPIO-2", "propio2@example.com");
        long doc = documento(p);
        mockMvc.perform(multipart(subirRuta(doc)).file(png()).header("Authorization", "Bearer " + token(p)))
                .andExpect(status().isOk());

        mockMvc.perform(get(subirRuta(doc))).andExpect(status().isUnauthorized());
        for (Rol r : new Rol[] { Rol.TECNICO, Rol.CLIENTE, Rol.ADMINISTRADOR, Rol.RECURSOS_HUMANOS }) {
            mockMvc.perform(get(subirRuta(doc)).header("Authorization", "Bearer " + rol(501L, r)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void sinArchivoODeOtroProveedorONoExistenteResponde404() throws Exception {
        Proveedor a = proveedor("PROPIO-3", "propio3@example.com");
        Proveedor b = proveedor("PROPIO-4", "propio4@example.com");
        long docA = documento(a);
        long docB = documento(b);
        mockMvc.perform(multipart(subirRuta(docA)).file(png()).header("Authorization", "Bearer " + token(a)))
                .andExpect(status().isOk());

        mockMvc.perform(get(subirRuta(docA)).header("Authorization", "Bearer " + token(b))).andExpect(status().isNotFound());
        mockMvc.perform(get(subirRuta(docB)).header("Authorization", "Bearer " + token(b))).andExpect(status().isNotFound());
        mockMvc.perform(get(subirRuta(987654)).header("Authorization", "Bearer " + token(b))).andExpect(status().isNotFound());
    }

    @Test
    void abrirElPropioArchivoSinPerfilResponde400() throws Exception {
        mockMvc.perform(get(subirRuta(1)).header("Authorization", "Bearer " + rol(424242L, Rol.PROVEEDOR)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void siElBucketFallaAbrirElPropioArchivoResponde502SinDetalleDelSdk() throws Exception {
        Proveedor p = proveedor("PROPIO-5", "propio5@example.com");
        long doc = documento(p);
        mockMvc.perform(multipart(subirRuta(doc)).file(png()).header("Authorization", "Bearer " + token(p)))
                .andExpect(status().isOk());
        almacen.fallando(true);

        String cuerpo = mockMvc.perform(get(subirRuta(doc)).header("Authorization", "Bearer " + token(p)))
                .andExpect(status().isBadGateway()).andReturn().getResponse().getContentAsString();

        assertThat(cuerpo).doesNotContain("detalle-sdk");
    }
}
