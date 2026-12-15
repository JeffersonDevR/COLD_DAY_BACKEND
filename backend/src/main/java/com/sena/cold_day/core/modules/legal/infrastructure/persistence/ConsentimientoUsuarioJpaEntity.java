package com.sena.cold_day.core.modules.legal.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

import com.sena.cold_day.core.modules.legal.domain.entities.ConsentimientoUsuario;
import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "consentimiento_usuario")
public class ConsentimientoUsuarioJpaEntity {

    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Rol rol;

    @Column(name = "documento_legal_id", nullable = false)
    private UUID documentoLegalId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", nullable = false, length = 64)
    private TipoDocumentoLegal tipoDocumento;

    @Column(name = "version_aceptada", nullable = false, length = 32)
    private String versionAceptada;

    @Column(nullable = false)
    private boolean aceptado;

    @Column(name = "fecha_hora_utc", nullable = false)
    private Instant fechaHoraUtc;

    @Column(name = "ip_origen", length = 64)
    private String ipOrigen;

    @Column(name = "user_agent", columnDefinition = "text")
    private String userAgent;

    @Column(name = "dispositivo_id", length = 128)
    private String dispositivoId;

    protected ConsentimientoUsuarioJpaEntity() {
    }

    public static ConsentimientoUsuarioJpaEntity fromDomain(ConsentimientoUsuario domain) {
        ConsentimientoUsuarioJpaEntity entity = new ConsentimientoUsuarioJpaEntity();
        entity.id = domain.getId();
        entity.usuarioId = domain.getUsuarioId();
        entity.rol = domain.getRol();
        entity.documentoLegalId = domain.getDocumentoLegalId();
        entity.tipoDocumento = domain.getTipoDocumento();
        entity.versionAceptada = domain.getVersionAceptada();
        entity.aceptado = domain.isAceptado();
        entity.fechaHoraUtc = domain.getFechaHoraUtc();
        entity.ipOrigen = domain.getIpOrigen();
        entity.userAgent = domain.getUserAgent();
        entity.dispositivoId = domain.getDispositivoId();
        return entity;
    }

    public ConsentimientoUsuario toDomain() {
        return ConsentimientoUsuario.reconstruir(id, usuarioId, rol, documentoLegalId,
                tipoDocumento, versionAceptada, aceptado, fechaHoraUtc, ipOrigen, userAgent, dispositivoId);
    }
}
