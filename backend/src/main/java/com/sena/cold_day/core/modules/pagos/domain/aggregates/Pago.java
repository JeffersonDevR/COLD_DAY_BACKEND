package com.sena.cold_day.core.modules.pagos.domain.aggregates;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.sena.cold_day.core.modules.pagos.domain.valueobjects.EstadoPago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.PagoId;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

/**
 * Agregado de pago desacoplado de cualquier pasarela externa.
 */
public class Pago {

    private final PagoId id;
    private final UUID otId;
    private final TipoPago tipo;
    private final String pasarela;
    private String referenciaExterna;
    private final String idempotencyKey;
    private final BigDecimal monto;
    private final String moneda;
    private EstadoPago estado;
    private final Instant creadoEn;
    private Instant confirmadoEn;

    private Pago(PagoId id, UUID otId, TipoPago tipo, String pasarela, String referenciaExterna,
            String idempotencyKey, BigDecimal monto, String moneda, EstadoPago estado,
            Instant creadoEn, Instant confirmadoEn) {
        this.id = Objects.requireNonNull(id);
        this.otId = Objects.requireNonNull(otId, "La orden de trabajo es requerida");
        this.tipo = Objects.requireNonNull(tipo, "El tipo de pago es requerido");
        this.pasarela = Objects.requireNonNull(pasarela, "La pasarela es requerida");
        this.referenciaExterna = referenciaExterna;
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "La llave de idempotencia es requerida");
        if (monto == null || monto.signum() <= 0) {
            throw new IllegalArgumentException("El monto debe ser positivo");
        }
        this.monto = monto;
        this.moneda = moneda == null || moneda.isBlank() ? "COP" : moneda;
        this.estado = Objects.requireNonNull(estado);
        this.creadoEn = Objects.requireNonNull(creadoEn);
        this.confirmadoEn = confirmadoEn;
    }

    public static Pago iniciar(UUID otId, TipoPago tipo, String pasarela,
            String idempotencyKey, BigDecimal monto, Instant ahora) {
        return new Pago(PagoId.nueva(), otId, tipo, pasarela, null, idempotencyKey,
                monto, "COP", EstadoPago.PENDIENTE, ahora, null);
    }

    @SuppressWarnings("java:S107")
    public static Pago reconstituir(PagoId id, UUID otId, TipoPago tipo, String pasarela,
            String referenciaExterna, String idempotencyKey, BigDecimal monto, String moneda,
            EstadoPago estado, Instant creadoEn, Instant confirmadoEn) {
        return new Pago(id, otId, tipo, pasarela, referenciaExterna, idempotencyKey,
                monto, moneda, estado, creadoEn, confirmadoEn);
    }

    public void asignarReferenciaExterna(String referenciaExterna) {
        if (referenciaExterna == null || referenciaExterna.isBlank()) {
            throw new IllegalArgumentException("La referencia externa es requerida");
        }
        this.referenciaExterna = referenciaExterna;
    }

    public void aprobar(Instant ahora) {
        if (this.estado == EstadoPago.APROBADO) {
            return;
        }
        if (this.estado != EstadoPago.PENDIENTE) {
            throw new IllegalStateException("Solo se puede aprobar un pago PENDIENTE, actual: " + this.estado);
        }
        this.estado = EstadoPago.APROBADO;
        this.confirmadoEn = Objects.requireNonNull(ahora);
    }

    public void rechazar(Instant ahora) {
        if (this.estado == EstadoPago.RECHAZADO) {
            return;
        }
        if (this.estado != EstadoPago.PENDIENTE) {
            throw new IllegalStateException("Solo se puede rechazar un pago PENDIENTE, actual: " + this.estado);
        }
        this.estado = EstadoPago.RECHAZADO;
        this.confirmadoEn = Objects.requireNonNull(ahora);
    }

    public void reembolsar(Instant ahora) {
        if (this.estado == EstadoPago.REEMBOLSADO) {
            return;
        }
        if (this.estado != EstadoPago.APROBADO) {
            throw new IllegalStateException("Solo se puede reembolsar un pago APROBADO, actual: " + this.estado);
        }
        this.estado = EstadoPago.REEMBOLSADO;
        this.confirmadoEn = Objects.requireNonNull(ahora);
    }

    public PagoId getId() { return id; }
    public UUID getOtId() { return otId; }
    public TipoPago getTipo() { return tipo; }
    public String getPasarela() { return pasarela; }
    public String getReferenciaExterna() { return referenciaExterna; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public BigDecimal getMonto() { return monto; }
    public String getMoneda() { return moneda; }
    public EstadoPago getEstado() { return estado; }
    public Instant getCreadoEn() { return creadoEn; }
    public Instant getConfirmadoEn() { return confirmadoEn; }
}
