package com.sena.cold_day.core.modules.pagos.infrastructure.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.EstadoPago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.PagoId;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pago", indexes = {
        @Index(name = "idx_pago_ot_id", columnList = "ot_id")
})
@Getter
@Setter
@NoArgsConstructor
public class PagoJpaEntity {

    @Id
    private UUID id;

    @Column(name = "ot_id", nullable = false)
    private UUID otId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", length = 20, nullable = false)
    private TipoPago tipo;

    @Column(name = "pasarela", length = 40, nullable = false)
    private String pasarela;

    @Column(name = "referencia_externa", length = 120, nullable = false, unique = true)
    private String referenciaExterna;

    @Column(name = "idempotency_key", length = 128, nullable = false, unique = true)
    private String idempotencyKey;

    @Column(name = "monto", precision = 14, scale = 2, nullable = false)
    private BigDecimal monto;

    @Column(name = "moneda", length = 3, nullable = false)
    private String moneda;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", length = 20, nullable = false)
    private EstadoPago estado;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "confirmado_en")
    private Instant confirmadoEn;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    public static PagoJpaEntity fromDomain(Pago source) {
        PagoJpaEntity target = new PagoJpaEntity();
        target.id = source.getId().valor();
        target.otId = source.getOtId();
        target.tipo = source.getTipo();
        target.pasarela = source.getPasarela();
        target.referenciaExterna = source.getReferenciaExterna();
        target.idempotencyKey = source.getIdempotencyKey();
        target.monto = source.getMonto();
        target.moneda = source.getMoneda();
        target.creadoEn = source.getCreadoEn();
        target.applyFromDomain(source);
        return target;
    }

    public void applyFromDomain(Pago source) {
        this.referenciaExterna = source.getReferenciaExterna();
        this.estado = source.getEstado();
        this.confirmadoEn = source.getConfirmadoEn();
    }

    public Pago toDomain() {
        return Pago.reconstituir(
                PagoId.desde(id),
                otId,
                tipo,
                pasarela,
                referenciaExterna,
                idempotencyKey,
                monto,
                moneda,
                estado,
                creadoEn,
                confirmadoEn);
    }
}
