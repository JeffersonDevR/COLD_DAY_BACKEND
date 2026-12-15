package com.sena.cold_day.core.modules.usuarios.infrastructure.api.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;
import com.sena.cold_day.support.FkFixtures;

@SpringBootTest
@AutoConfigureMockMvc
class EliminarCuentaIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JwtTokenIssuer tokenIssuer;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void eliminarCuentaRequiereAutenticacion() throws Exception {
        mockMvc.perform(delete("/api/v1/usuarios/mi-cuenta")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirmado\": true}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void clienteConOtActivaNoPuedeEliminarCuenta() throws Exception {
        FkFixtures fixtures = new FkFixtures(jdbc);
        long usuarioId = fixtures.usuario("CLIENTE");
        UUID clienteId = UUID.randomUUID();
        jdbc.update("INSERT INTO clientes (id, usuario_id, tipo, direccion_principal, activo) VALUES (?, ?, 'B2C', 'Calle 1', true)",
                clienteId, usuarioId);
        jdbc.update("INSERT INTO ot (id, cliente_id, estado, auxiliares_requeridos, version) VALUES (?, ?, 'BUSCANDO_TECNICO', 0, 0)",
                UUID.randomUUID(), clienteId);

        String token = tokenIssuer.emitir(new UsuarioId(usuarioId), "Cliente", Set.of(Rol.CLIENTE), Rol.CLIENTE, 0).valor();

        mockMvc.perform(delete("/api/v1/usuarios/mi-cuenta")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirmado\": true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.fieldErrors[0]").value("CUENTA_CON_OPERACIONES_ACTIVAS"));
    }

    @Test
    void clienteConOtFinalizadaAnonimizaPiiConservaOtEInvalidaJwt() throws Exception {
        FkFixtures fixtures = new FkFixtures(jdbc);
        long usuarioId = fixtures.usuario("CLIENTE");
        UUID clienteId = UUID.randomUUID();
        UUID otId = UUID.randomUUID();
        jdbc.update("INSERT INTO clientes (id, usuario_id, tipo, direccion_principal, latitud, longitud, activo) VALUES (?, ?, 'B2C', 'Calle 10 # 5', 7.88, -72.5, true)",
                clienteId, usuarioId);
        jdbc.update("INSERT INTO ot (id, cliente_id, estado, auxiliares_requeridos, version) VALUES (?, ?, 'FINALIZADA', 0, 0)",
                otId, clienteId);

        String token = tokenIssuer.emitir(new UsuarioId(usuarioId), "Cliente", Set.of(Rol.CLIENTE), Rol.CLIENTE, 0).valor();

        mockMvc.perform(delete("/api/v1/usuarios/mi-cuenta")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"confirmado\": true}"))
                .andExpect(status().isNoContent());

        Map<String, Object> usuarioRow = jdbc.queryForMap(
                "SELECT nombre, correo, telefono, activo, token_version, fecha_eliminacion_utc FROM usuario WHERE id = ?",
                usuarioId);
        assertThat((String) usuarioRow.get("nombre")).startsWith("Usuario Eliminado #");
        assertThat((String) usuarioRow.get("correo")).startsWith("deleted_").endsWith("@anon.coldday.local");
        assertThat(usuarioRow.get("telefono")).isNull();
        assertThat(usuarioRow.get("activo")).isEqualTo(false);
        assertThat(((Number) usuarioRow.get("token_version")).intValue()).isEqualTo(1);
        assertThat(usuarioRow.get("fecha_eliminacion_utc")).isNotNull();

        Map<String, Object> clienteRow = jdbc.queryForMap(
                "SELECT direccion_principal, latitud, longitud, activo FROM clientes WHERE id = ?", clienteId);
        assertThat(clienteRow.get("direccion_principal")).isNull();
        assertThat(clienteRow.get("latitud")).isNull();
        assertThat(clienteRow.get("longitud")).isNull();
        assertThat(clienteRow.get("activo")).isEqualTo(false);

        Integer otCount = jdbc.queryForObject("SELECT COUNT(*) FROM ot WHERE id = ?", Integer.class, otId);
        assertThat(otCount).isEqualTo(1);

        // El JWT anterior ya no es valido tras incrementar token_version y desactivar cuenta.
        mockMvc.perform(get("/api/v1/usuarios/me")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }
}
