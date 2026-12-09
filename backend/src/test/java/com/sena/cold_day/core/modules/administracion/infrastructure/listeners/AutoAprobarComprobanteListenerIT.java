package com.sena.cold_day.core.modules.administracion.infrastructure.listeners;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;
import com.sena.cold_day.core.shared.infrastructure.storage.ArchivosDePrueba;
import com.sena.cold_day.support.FkFixtures;

@SpringBootTest(properties = "app.consignacion.autoaprobar=true")
@AutoConfigureMockMvc
// Contexto propio por la bandera: se cierra al terminar para no acumular memoria en la suite.
@DirtiesContext
class AutoAprobarComprobanteListenerIT {

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired LiquidacionRepository liquidaciones;
    @Autowired JwtTokenIssuer tokenIssuer;

    @Test
    void subirElArchivoYEnviarLaReferenciaApruebaYLiberaAlTecnico() throws Exception {
        FkFixtures fx = new FkFixtures(jdbc);
        UUID tecnico = fx.tecnico(UUID.randomUUID());
        jdbc.update("UPDATE tecnico SET estado_validacion = 'APROBADO', "
                + "estado_operativo = 'BLOQUEADO_POR_LIQUIDACION' WHERE id = ?", tecnico);
        UUID ot = fx.ot(UUID.randomUUID());
        jdbc.update("UPDATE ot SET radio_km = 5 WHERE id = ?", ot);
        Liquidacion l = liquidaciones.save(Liquidacion.registrar(OtId.desde(ot), TecnicoId.desde(tecnico),
                new BigDecimal("100000.00"), MedioPago.EFECTIVO, new BigDecimal("0.10"), Instant.now()));
        Long usuarioId = jdbc.queryForObject("SELECT usuario_id FROM tecnico WHERE id = ?", Long.class, tecnico);
        String token = "Bearer " + tokenIssuer.emitir(new UsuarioId(usuarioId), Rol.TECNICO, 0).valor();
        String ruta = "/api/v1/liquidaciones/" + l.getId().valor() + "/comprobante";

        mockMvc.perform(multipart(ruta + "/archivo")
                .file(new MockMultipartFile("archivo", "c.jpg", "image/jpeg", ArchivosDePrueba.jpg()))
                .header("Authorization", token)).andExpect(status().isOk());
        mockMvc.perform(post(ruta).header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"comprobanteUrl\":\"REF-123\"}")).andExpect(status().isOk());

        esperar(() -> "FUERA_DE_SERVICIO".equals(jdbc.queryForObject(
                "SELECT estado_operativo FROM tecnico WHERE id = ?", String.class, tecnico)));
        Liquidacion aprobada = liquidaciones.buscarPorId(l.getId()).orElseThrow();
        assertThat(aprobada.getEstado()).isEqualTo(EstadoLiquidacion.APROBADA);
        assertThat(aprobada.getAprobadaPor()).isEqualTo("SISTEMA");
    }

    private static void esperar(BooleanSupplier condicion) throws InterruptedException {
        Instant limite = Instant.now().plus(Duration.ofSeconds(10));
        while (!condicion.getAsBoolean()) {
            assertThat(Instant.now()).as("esperando la aprobación automática").isBefore(limite);
            Thread.sleep(100);
        }
    }
}
