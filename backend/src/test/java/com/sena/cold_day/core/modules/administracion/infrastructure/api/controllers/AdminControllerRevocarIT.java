package com.sena.cold_day.core.modules.administracion.infrastructure.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.ArchivoAdjunto;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;
import com.sena.cold_day.support.FkFixtures;

@SpringBootTest
@AutoConfigureMockMvc
class AdminControllerRevocarIT {

    @Autowired MockMvc mockMvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired LiquidacionRepository liquidaciones;
    @Autowired JwtTokenIssuer tokenIssuer;

    @Test
    void soloContabilidadYAdminRevocan_yElTecnicoQuedaBloqueado() throws Exception {
        FkFixtures fx = new FkFixtures(jdbc);
        UUID tecnico = fx.tecnico(UUID.randomUUID());
        jdbc.update("UPDATE tecnico SET estado_validacion = 'APROBADO', "
                + "estado_operativo = 'FUERA_DE_SERVICIO' WHERE id = ?", tecnico);
        UUID ot = fx.ot(UUID.randomUUID());
        jdbc.update("UPDATE ot SET radio_km = 5 WHERE id = ?", ot);
        Liquidacion l = Liquidacion.registrar(OtId.desde(ot), TecnicoId.desde(tecnico),
                new BigDecimal("100000.00"), MedioPago.EFECTIVO, new BigDecimal("0.10"), Instant.now());
        l.adjuntarArchivo(new ArchivoAdjunto("comprobantes/x/a.jpg", "image/jpeg", Instant.EPOCH));
        l.cargarComprobante("REF-1");
        l.aprobarAutomaticamente(Instant.now());
        liquidaciones.save(l);
        String ruta = "/api/v1/admin/liquidaciones/" + l.getId().valor() + "/revocar";
        String cuerpo = "{\"motivo\":\"No corresponde\"}";

        mockMvc.perform(post(ruta).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(ruta).header("Authorization", token(501L, Rol.TECNICO))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo)).andExpect(status().isForbidden());

        String contable = token(700L, Rol.CONTABLE);
        mockMvc.perform(post(ruta).header("Authorization", contable).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\" \"}")).andExpect(status().isBadRequest());
        mockMvc.perform(post(ruta).header("Authorization", contable).contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo)).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.aprobadaPor").value("REVOCADA"));
        assertThat(jdbc.queryForObject("SELECT estado_operativo FROM tecnico WHERE id = ?", String.class, tecnico))
                .isEqualTo("BLOQUEADO_POR_LIQUIDACION");
        mockMvc.perform(post(ruta).header("Authorization", contable).contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo)).andExpect(status().isConflict());
    }

    private String token(long usuarioId, Rol rol) {
        return "Bearer " + tokenIssuer.emitir(new UsuarioId(usuarioId), rol, 0).valor();
    }
}
