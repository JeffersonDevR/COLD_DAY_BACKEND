package com.sena.cold_day.core.modules.legal.domain.entities;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;

/**
 * Registro inmutable (append-only) de aceptacion o revocacion de un documento legal.
 */
public class ConsentimientoUsuario {

    private final UUID id;
    private final Long usuarioId;
    private final Rol rol;
    private final UUID documentoLegalId;
    private final TipoDocumentoLegal tipoDocumento;
    private final String versionAceptada;
    private final boolean aceptado;
    private final Instant fechaHoraUtc;
    private final String ipOrigen;
    private final String userAgent;
    private final String dispositivoId;

    private ConsentimientoUsuario(UUID id, Long usuarioId, Rol rol, UUID documentoLegalId,
            TipoDocumentoLegal tipoDocumento, String versionAceptada, boolean aceptado,
            Instant fechaHoraUtc, String ipOrigen, String userAgent, String dispositivoId) {
        this.id = Objects.requireNonNull(id, "id es obligatorio");
        this.usuarioId = Objects.requireNonNull(usuarioId, "usuarioId es obligatorio");
        this.rol = Objects.requireNonNull(rol, "rol es obligatorio");
        this.documentoLegalId = Objects.requireNonNull(documentoLegalId, "documentoLegalId es obligatorio");
        this.tipoDocumento = Objects.requireNonNull(tipoDocumento, "tipoDocumento es obligatorio");
        if (versionAceptada == null || versionAceptada.isBlank()) {
            throw new IllegalArgumentException("versionAceptada no puede ser vacia");
        }
        this.versionAceptada = versionAceptada.trim();
        this.aceptado = aceptado;
        this.fechaHoraUtc = Objects.requireNonNull(fechaHoraUtc, "fechaHoraUtc es obligatorio");
        this.ipOrigen = normalizarOpcional(ipOrigen);
        this.userAgent = normalizarOpcional(userAgent);
        this.dispositivoId = normalizarOpcional(dispositivoId);
    }

    public static ConsentimientoUsuario registrar(Long usuarioId, Rol rol, UUID documentoLegalId,
            TipoDocumentoLegal tipoDocumento, String versionAceptada, boolean aceptado,
            Instant fechaHoraUtc, String ipOrigen, String userAgent, String dispositivoId) {
        return new ConsentimientoUsuario(UUID.randomUUID(), usuarioId, rol, documentoLegalId,
                tipoDocumento, versionAceptada, aceptado, fechaHoraUtc, ipOrigen, userAgent, dispositivoId);
    }

    public static ConsentimientoUsuario reconstruir(UUID id, Long usuarioId, Rol rol, UUID documentoLegalId,
            TipoDocumentoLegal tipoDocumento, String versionAceptada, boolean aceptado,
            Instant fechaHoraUtc, String ipOrigen, String userAgent, String dispositivoId) {
        return new ConsentimientoUsuario(id, usuarioId, rol, documentoLegalId, tipoDocumento,
                versionAceptada, aceptado, fechaHoraUtc, ipOrigen, userAgent, dispositivoId);
    }

    private static String normalizarOpcional(String valor) {
        return (valor == null || valor.isBlank()) ? null : valor.trim();
    }

    public UUID getId() {
        return id;
    }

    public Long getUsuarioId() {
        return usuarioId;
    }

    public Rol getRol() {
        return rol;
    }

    public UUID getDocumentoLegalId() {
        return documentoLegalId;
    }

    public TipoDocumentoLegal getTipoDocumento() {
        return tipoDocumento;
    }

    public String getVersionAceptada() {
        return versionAceptada;
    }

    public boolean isAceptado() {
        return aceptado;
    }

    public Instant getFechaHoraUtc() {
        return fechaHoraUtc;
    }

    public String getIpOrigen() {
        return ipOrigen;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public String getDispositivoId() {
        return dispositivoId;
    }
}
