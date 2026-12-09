package com.sena.cold_day.core.modules.administracion.infrastructure.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;
import com.sena.cold_day.support.AlmacenArchivosEnMemoria;
import com.sena.cold_day.support.FkFixtures;

@SpringBootTest
@AutoConfigureMockMvc
class ComprobanteArchivoControllerIT {

    private static final byte[] JPG = com.sena.cold_day.core.shared.infrastructure.storage.ArchivosDePrueba.jpg();

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired LiquidacionRepository liquidaciones;
    @Autowired JwtTokenIssuer tokenIssuer;
    @Autowired AlmacenArchivosEnMemoria almacen;
    FkFixtures fx;

    @BeforeEach
    void preparar() {
        almacen.reiniciar();
        fx = new FkFixtures(jdbc);
    }

    private UUID tecnico() {
        return fx.tecnico(UUID.randomUUID());
    }

    private String tokenTecnico(UUID tecnicoId) {
        Long usuarioId = jdbc.queryForObject("SELECT usuario_id FROM tecnico WHERE id = ?", Long.class, tecnicoId);
        return tokenIssuer.emitir(new UsuarioId(usuarioId), Rol.TECNICO, 0).valor();
    }

    private String token(long usuarioId, Rol rol) {
        return tokenIssuer.emitir(new UsuarioId(usuarioId), rol, 0).valor();
    }

    /** El fixture de OT deja radio_km nulo y la entidad lo lee como primitivo: se completa aqui. */
    private UUID ot() {
        UUID id = fx.ot(UUID.randomUUID());
        jdbc.update("UPDATE ot SET radio_km = 5 WHERE id = ?", id);
        return id;
    }

    private Liquidacion liquidacion(UUID tecnicoId) {
        return liquidaciones.save(Liquidacion.registrar(OtId.desde(ot()),
                TecnicoId.desde(tecnicoId), new BigDecimal("100000.00"), MedioPago.EFECTIVO,
                new BigDecimal("0.10"), Instant.now()));
    }

    private static MockMultipartFile jpg() {
        return new MockMultipartFile("archivo", "consignacion.jpg", "image/jpeg", JPG);
    }

    private static String subirRuta(Liquidacion l) {
        return "/api/v1/liquidaciones/" + l.getId().valor() + "/comprobante/archivo";
    }

    private static String verRuta(Liquidacion l) {
        return "/api/v1/admin/liquidaciones/" + l.getId().valor() + "/comprobante/archivo";
    }

    @Test
    void subirRequiereSesionYRolTecnico() throws Exception {
        Liquidacion l = liquidacion(tecnico());
        mockMvc.perform(multipart(subirRuta(l)).file(jpg())).andExpect(status().isUnauthorized());
        for (Rol r : new Rol[] { Rol.CLIENTE, Rol.CONTABLE, Rol.ADMINISTRADOR }) {
            mockMvc.perform(multipart(subirRuta(l)).file(jpg()).header("Authorization", "Bearer " + token(501L, r)))
                    .andExpect(status().isForbidden());
        }
        assertThat(almacen.objetos()).isEmpty();
    }

    @Test
    void tecnicoAsignadoSubeElArchivoYLuegoEnviaLaReferencia() throws Exception {
        UUID tecnico = tecnico();
        Liquidacion l = liquidacion(tecnico);
        String t = "Bearer " + tokenTecnico(tecnico);

        String json = mockMvc.perform(multipart(subirRuta(l)).file(jpg()).header("Authorization", t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tieneArchivo").value(true))
                .andExpect(jsonPath("$.estado").value("PENDIENTE_CONSIGNACION"))
                .andReturn().getResponse().getContentAsString();

        assertThat(json).doesNotContain("comprobantes/");
        assertThat(almacen.objetos().keySet()).hasSize(1)
                .allMatch(k -> k.startsWith("comprobantes/" + l.getId().valor() + "/") && k.endsWith(".jpg"));

        // La referencia sigue funcionando como siempre.
        mockMvc.perform(post("/api/v1/liquidaciones/" + l.getId().valor() + "/comprobante").header("Authorization", t)
                .contentType(MediaType.APPLICATION_JSON).content("{\"comprobanteUrl\":\"REF-123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("EN_VERIFICACION"))
                .andExpect(jsonPath("$.tieneArchivo").value(true));
    }

    @Test
    void laReferenciaExigeArchivoYNoAdmiteEnlaces() throws Exception {
        UUID tecnico = tecnico();
        Liquidacion l = liquidacion(tecnico);
        String t = "Bearer " + tokenTecnico(tecnico);
        String ruta = "/api/v1/liquidaciones/" + l.getId().valor() + "/comprobante";

        mockMvc.perform(post(ruta).header("Authorization", t).contentType(MediaType.APPLICATION_JSON)
                .content("{\"comprobanteUrl\":\"REF-123\"}")).andExpect(status().isConflict());
        mockMvc.perform(multipart(subirRuta(l)).file(jpg()).header("Authorization", t)).andExpect(status().isOk());
        mockMvc.perform(post(ruta).header("Authorization", t).contentType(MediaType.APPLICATION_JSON)
                .content("{\"comprobanteUrl\":\"https://ejemplo.test/x\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void tecnicoQueNoEsElAsignadoNoSubeNada() throws Exception {
        Liquidacion l = liquidacion(tecnico());
        mockMvc.perform(multipart(subirRuta(l)).file(jpg()).header("Authorization", "Bearer " + tokenTecnico(tecnico())))
                .andExpect(status().isForbidden());
        assertThat(almacen.objetos()).isEmpty();
    }

    @Test
    void soloSePuedeAdjuntarEnPendienteORechazada() throws Exception {
        UUID tecnico = tecnico();
        String t = "Bearer " + tokenTecnico(tecnico);

        Liquidacion enVerificacion = liquidacion(tecnico);
        enVerificacion.adjuntarArchivo(new com.sena.cold_day.core.shared.domain.ArchivoAdjunto(
                "comprobantes/x/a.jpg", "image/jpeg", java.time.Instant.EPOCH));
        enVerificacion.cargarComprobante("REF-1");
        liquidaciones.save(enVerificacion);
        mockMvc.perform(multipart(subirRuta(enVerificacion)).file(jpg()).header("Authorization", t))
                .andExpect(status().isConflict());

        Liquidacion aprobada = liquidacion(tecnico);
        aprobada.adjuntarArchivo(new com.sena.cold_day.core.shared.domain.ArchivoAdjunto(
                "comprobantes/x/a.jpg", "image/jpeg", java.time.Instant.EPOCH));
        aprobada.cargarComprobante("REF-2");
        aprobada.aprobar(Instant.now());
        liquidaciones.save(aprobada);
        mockMvc.perform(multipart(subirRuta(aprobada)).file(jpg()).header("Authorization", t))
                .andExpect(status().isConflict());
        assertThat(almacen.objetos()).isEmpty();

        Liquidacion rechazada = liquidacion(tecnico);
        rechazada.adjuntarArchivo(new com.sena.cold_day.core.shared.domain.ArchivoAdjunto(
                "comprobantes/x/a.jpg", "image/jpeg", java.time.Instant.EPOCH));
        rechazada.cargarComprobante("REF-3");
        rechazada.rechazar("Borroso", Instant.now());
        liquidaciones.save(rechazada);
        mockMvc.perform(multipart(subirRuta(rechazada)).file(jpg()).header("Authorization", t))
                .andExpect(status().isOk());
        assertThat(almacen.objetos()).hasSize(1);
    }

    @Test
    void rechazaArchivosInvalidosYSinBucketResponde503() throws Exception {
        UUID tecnico = tecnico();
        Liquidacion l = liquidacion(tecnico);
        String t = "Bearer " + tokenTecnico(tecnico);
        mockMvc.perform(multipart(subirRuta(l)).header("Authorization", t)).andExpect(status().isBadRequest());
        mockMvc.perform(multipart(subirRuta(l))
                .file(new MockMultipartFile("archivo", "x.jpg", "image/jpeg", "MZ-exe".getBytes()))
                .header("Authorization", t)).andExpect(status().isBadRequest());
        almacen.disponible(false);
        mockMvc.perform(multipart(subirRuta(l)).file(jpg()).header("Authorization", t))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void contabilidadYAdminAbrenElComprobanteConEnlaceTemporal() throws Exception {
        UUID tecnico = tecnico();
        Liquidacion l = liquidacion(tecnico);
        String contable = "Bearer " + token(700L, Rol.CONTABLE);

        mockMvc.perform(get(verRuta(l))).andExpect(status().isUnauthorized());
        mockMvc.perform(get(verRuta(l)).header("Authorization", "Bearer " + tokenTecnico(tecnico)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(verRuta(l)).header("Authorization", "Bearer " + token(701L, Rol.RECURSOS_HUMANOS)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(verRuta(l)).header("Authorization", contable)).andExpect(status().isNotFound());

        mockMvc.perform(multipart(subirRuta(l)).file(jpg()).header("Authorization", "Bearer " + tokenTecnico(tecnico)))
                .andExpect(status().isOk());
        mockMvc.perform(get(verRuta(l)).header("Authorization", contable)).andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(containsString("X-Amz-Expires=300")))
                .andExpect(jsonPath("$.venceEn").isNotEmpty());
        mockMvc.perform(get(verRuta(l)).header("Authorization", "Bearer " + token(999L, Rol.ADMINISTRADOR)))
                .andExpect(status().isOk());
    }

    @Test
    void elTecnicoAsignadoAbreSuPropioComprobanteConUnEnlaceDeCincoMinutos() throws Exception {
        UUID tecnico = tecnico();
        Liquidacion l = liquidacion(tecnico);
        String t = "Bearer " + tokenTecnico(tecnico);
        mockMvc.perform(multipart(subirRuta(l)).file(jpg()).header("Authorization", t)).andExpect(status().isOk());

        mockMvc.perform(get(subirRuta(l)).header("Authorization", t)).andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value(containsString("X-Amz-Expires=300")))
                .andExpect(jsonPath("$.venceEn").isNotEmpty());
    }

    @Test
    void abrirElPropioComprobanteRequiereSesionYRolTecnico() throws Exception {
        UUID tecnico = tecnico();
        Liquidacion l = liquidacion(tecnico);
        mockMvc.perform(multipart(subirRuta(l)).file(jpg()).header("Authorization", "Bearer " + tokenTecnico(tecnico)))
                .andExpect(status().isOk());

        mockMvc.perform(get(subirRuta(l))).andExpect(status().isUnauthorized());
        for (Rol r : new Rol[] { Rol.CLIENTE, Rol.CONTABLE, Rol.RECURSOS_HUMANOS, Rol.PROVEEDOR }) {
            mockMvc.perform(get(subirRuta(l)).header("Authorization", "Bearer " + token(501L, r)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void otroTecnicoNoPuedeAbrirElComprobanteAjeno() throws Exception {
        UUID duenio = tecnico();
        Liquidacion l = liquidacion(duenio);
        mockMvc.perform(multipart(subirRuta(l)).file(jpg()).header("Authorization", "Bearer " + tokenTecnico(duenio)))
                .andExpect(status().isOk());

        mockMvc.perform(get(subirRuta(l)).header("Authorization", "Bearer " + tokenTecnico(tecnico())))
                .andExpect(status().isForbidden());
    }

    @Test
    void sinArchivoOLiquidacionInexistenteResponde404() throws Exception {
        UUID tecnico = tecnico();
        Liquidacion sinArchivo = liquidacion(tecnico);
        String t = "Bearer " + tokenTecnico(tecnico);

        mockMvc.perform(get(subirRuta(sinArchivo)).header("Authorization", t)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/liquidaciones/" + UUID.randomUUID() + "/comprobante/archivo").header("Authorization", t))
                .andExpect(status().isNotFound());
    }
}
