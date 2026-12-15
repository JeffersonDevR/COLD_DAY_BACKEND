package com.sena.cold_day.core.modules.usuarios.infrastructure.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.sena.cold_day.core.modules.usuarios.domain.exception.CuentaNoEliminableException;
import com.sena.cold_day.core.modules.usuarios.domain.services.EliminacionCuentaGuardPort;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

@Component
public class EliminacionCuentaGuardAdapter implements EliminacionCuentaGuardPort {

    private final JdbcTemplate jdbc;

    public EliminacionCuentaGuardAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void validarSinOperacionesActivas(UsuarioId usuarioId) {
        Long uid = usuarioId.valor();

        Integer otClienteActivas = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM ot o
                JOIN clientes c ON o.cliente_id = c.id
                WHERE c.usuario_id = ?
                  AND o.estado NOT IN ('FINALIZADA', 'CANCELADA', 'SIN_TECNICOS_DISPONIBLES')
                """, Integer.class, uid);
        if (otClienteActivas != null && otClienteActivas > 0) {
            throw new CuentaNoEliminableException(
                    "No puedes eliminar tu cuenta mientras tengas ordenes de trabajo activas");
        }

        Integer otTecnicoActivas = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM ot o
                JOIN tecnico t ON o.tecnico_id = t.id
                WHERE t.usuario_id = ?
                  AND o.estado NOT IN ('FINALIZADA', 'CANCELADA', 'SIN_TECNICOS_DISPONIBLES')
                """, Integer.class, uid);
        if (otTecnicoActivas != null && otTecnicoActivas > 0) {
            throw new CuentaNoEliminableException(
                    "No puedes eliminar tu cuenta mientras tengas ordenes asignadas activas");
        }

        Integer liquidacionesPendientes = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM liquidacion l
                JOIN tecnico t ON l.tecnico_id = t.id
                WHERE t.usuario_id = ?
                  AND l.estado IN ('PENDIENTE_CONSIGNACION', 'EN_VERIFICACION', 'RECHAZADA')
                """, Integer.class, uid);
        if (liquidacionesPendientes != null && liquidacionesPendientes > 0) {
            throw new CuentaNoEliminableException(
                    "No puedes eliminar tu cuenta con liquidaciones pendientes");
        }

        Integer disputasAbiertas = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM disputa d
                JOIN ot o ON d.ot_id = o.id
                LEFT JOIN clientes c ON o.cliente_id = c.id
                LEFT JOIN tecnico t ON o.tecnico_id = t.id
                WHERE (c.usuario_id = ? OR t.usuario_id = ?)
                  AND d.estado = 'ABIERTA'
                """, Integer.class, uid, uid);
        if (disputasAbiertas != null && disputasAbiertas > 0) {
            throw new CuentaNoEliminableException(
                    "No puedes eliminar tu cuenta mientras tengas disputas abiertas");
        }

        Integer insumosPendientes = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM oferta_insumo oi
                JOIN proveedor p ON oi.proveedor_id = p.id
                JOIN requerimiento_insumo ri ON oi.requerimiento_id = ri.id
                WHERE p.usuario_id = ?
                  AND oi.estado = 'ACEPTADA'
                  AND ri.estado IN ('SOLICITADO', 'ASIGNADO')
                """, Integer.class, uid);
        if (insumosPendientes != null && insumosPendientes > 0) {
            throw new CuentaNoEliminableException(
                    "No puedes eliminar tu cuenta con requerimientos de insumos pendientes");
        }
    }

    @Override
    public void anonimizarPerfiles(UsuarioId usuarioId, String shortUuid) {
        Long uid = usuarioId.valor();
        String nombreAnon = "Usuario Eliminado #" + shortUuid;
        String idAnon = "DEL-" + shortUuid;

        jdbc.update("""
                UPDATE clientes
                SET direccion_principal = NULL,
                    latitud = NULL,
                    longitud = NULL,
                    activo = FALSE
                WHERE usuario_id = ?
                """, uid);

        jdbc.update("""
                UPDATE tecnico
                SET numero_identificacion = ?,
                    latitud = NULL,
                    longitud = NULL,
                    tracking_activo = FALSE,
                    ubicacion_actualizada_en = NULL,
                    activo = FALSE
                WHERE usuario_id = ?
                """, idAnon, uid);

        jdbc.update("""
                UPDATE proveedor
                SET razon_social = ?,
                    nit = ?,
                    telefono = NULL,
                    direccion = NULL,
                    latitud = NULL,
                    longitud = NULL,
                    activo = FALSE
                WHERE usuario_id = ?
                """, nombreAnon, idAnon, uid);
    }
}
