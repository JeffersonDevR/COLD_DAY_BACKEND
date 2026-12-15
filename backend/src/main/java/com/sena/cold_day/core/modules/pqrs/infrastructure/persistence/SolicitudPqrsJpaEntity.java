package com.sena.cold_day.core.modules.pqrs.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

import com.sena.cold_day.core.modules.pqrs.domain.aggregates.SolicitudPqrs;
import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.EstadoPqrs;
import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.TipoPqrs;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "solicitud_pqrs")
public class SolicitudPqrsJpaEntity {

    @Id
    private UUID id;

    @Column(name = "numero_radicado", nullable = false, unique = true, length = 32)
    private String numeroRadicado;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "ot_id")
    private UUID otId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoPqrs tipo;

    @Column(nullable = false, columnDefinition = "text")
    private String descripcion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoPqrs estado;

    @Column(name = "fecha_creacion_utc", nullable = false)
    private Instant fechaCreacionUtc;

    @Column(name = "fecha_limite_respuesta_utc", nullable = false)
    private Instant fechaLimiteRespuestaUtc;

    protected SolicitudPqrsJpaEntity() {
    }

    public static SolicitudPqrsJpaEntity fromDomain(SolicitudPqrs domain) {
        SolicitudPqrsJpaEntity entity = new SolicitudPqrsJpaEntity();
        entity.id = domain.getId();
        entity.numeroRadicado = domain.getNumeroRadicado();
        entity.usuarioId = domain.getUsuarioId();
        entity.otId = domain.getOtId();
        entity.tipo = domain.getTipo();
        entity.descripcion = domain.getDescripcion();
        entity.estado = domain.getEstado();
        entity.fechaCreacionUtc = domain.getFechaCreacionUtc();
        entity.fechaLimiteRespuestaUtc = domain.getFechaLimiteRespuestaUtc();
        return entity;
    }

    public SolicitudPqrs toDomain() {
        return SolicitudPqrs.reconstruir(id, numeroRadicado, usuarioId, otId, tipo,
                descripcion, estado, fechaCreacionUtc, fechaLimiteRespuestaUtc);
    }
}
