package com.sena.cold_day.core.modules.pqrs.domain.aggregates;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.CalculadoraDiasHabiles;
import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.EstadoPqrs;
import com.sena.cold_day.core.modules.pqrs.domain.valueobjects.TipoPqrs;

public class SolicitudPqrs {

    private static final int DIAS_HABILES_RESPUESTA = 15;

    private final UUID id;
    private final String numeroRadicado;
    private final Long usuarioId;
    private final UUID otId;
    private final TipoPqrs tipo;
    private final String descripcion;
    private EstadoPqrs estado;
    private final Instant fechaCreacionUtc;
    private final Instant fechaLimiteRespuestaUtc;

    private SolicitudPqrs(UUID id, String numeroRadicado, Long usuarioId, UUID otId,
            TipoPqrs tipo, String descripcion, EstadoPqrs estado,
            Instant fechaCreacionUtc, Instant fechaLimiteRespuestaUtc) {
        this.id = Objects.requireNonNull(id, "id requerido");
        if (numeroRadicado == null || numeroRadicado.isBlank()) {
            throw new IllegalArgumentException("numeroRadicado requerido");
        }
        this.numeroRadicado = numeroRadicado.trim();
        this.usuarioId = usuarioId;
        this.otId = otId;
        this.tipo = Objects.requireNonNull(tipo, "tipo requerido");
        if (descripcion == null || descripcion.isBlank()) {
            throw new IllegalArgumentException("descripcion requerida");
        }
        this.descripcion = descripcion.trim();
        this.estado = Objects.requireNonNull(estado, "estado requerido");
        this.fechaCreacionUtc = Objects.requireNonNull(fechaCreacionUtc, "fechaCreacionUtc requerida");
        this.fechaLimiteRespuestaUtc = Objects.requireNonNull(fechaLimiteRespuestaUtc, "fechaLimiteRespuestaUtc requerida");
    }

    public static SolicitudPqrs radicar(String numeroRadicado, Long usuarioId, UUID otId,
            TipoPqrs tipo, String descripcion, Instant ahora) {
        Instant fechaLimite = CalculadoraDiasHabiles.sumarDiasHabiles(ahora, DIAS_HABILES_RESPUESTA);
        return new SolicitudPqrs(UUID.randomUUID(), numeroRadicado, usuarioId, otId,
                tipo, descripcion, EstadoPqrs.ABIERTA, ahora, fechaLimite);
    }

    public static SolicitudPqrs reconstruir(UUID id, String numeroRadicado, Long usuarioId, UUID otId,
            TipoPqrs tipo, String descripcion, EstadoPqrs estado,
            Instant fechaCreacionUtc, Instant fechaLimiteRespuestaUtc) {
        return new SolicitudPqrs(id, numeroRadicado, usuarioId, otId, tipo, descripcion,
                estado, fechaCreacionUtc, fechaLimiteRespuestaUtc);
    }

    public UUID getId() { return id; }
    public String getNumeroRadicado() { return numeroRadicado; }
    public Long getUsuarioId() { return usuarioId; }
    public UUID getOtId() { return otId; }
    public TipoPqrs getTipo() { return tipo; }
    public String getDescripcion() { return descripcion; }
    public EstadoPqrs getEstado() { return estado; }
    public Instant getFechaCreacionUtc() { return fechaCreacionUtc; }
    public Instant getFechaLimiteRespuestaUtc() { return fechaLimiteRespuestaUtc; }
}
