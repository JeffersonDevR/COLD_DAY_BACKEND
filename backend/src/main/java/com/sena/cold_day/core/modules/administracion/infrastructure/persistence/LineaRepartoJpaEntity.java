package com.sena.cold_day.core.modules.administracion.infrastructure.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.LineaReparto;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.BeneficiarioReparto;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.ConceptoReparto;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoReparto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Mapeo JPA de una linea del reparto del cobro (V31). */
@Entity
@Table(name = "reparto_cobro_linea", indexes = {
        @Index(name = "idx_reparto_linea_ot_id", columnList = "ot_id"),
        @Index(name = "idx_reparto_linea_beneficiario", columnList = "beneficiario_id")
})
@Getter
@Setter
@NoArgsConstructor
public class LineaRepartoJpaEntity {

    @Id
    private UUID id;

    @Column(name = "ot_id", nullable = false)
    private UUID otId;

    @Enumerated(EnumType.STRING)
    @Column(name = "beneficiario", length = 20, nullable = false)
    private BeneficiarioReparto beneficiario;

    @Column(name = "beneficiario_id")
    private UUID beneficiarioId;

    @Enumerated(EnumType.STRING)
    @Column(name = "concepto", length = 30, nullable = false)
    private ConceptoReparto concepto;

    @Column(name = "bruto", precision = 14, scale = 2, nullable = false)
    private BigDecimal bruto;

    @Column(name = "porcentaje_comision", precision = 5, scale = 4, nullable = false)
    private BigDecimal porcentajeComision;

    @Column(name = "comision", precision = 14, scale = 2, nullable = false)
    private BigDecimal comision;

    @Column(name = "neto", precision = 14, scale = 2, nullable = false)
    private BigDecimal neto;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", length = 20, nullable = false)
    private EstadoReparto estado;

    @Column(name = "creada_en", nullable = false)
    private Instant creadaEn;

    public static LineaRepartoJpaEntity fromDomain(LineaReparto linea) {
        LineaRepartoJpaEntity entity = new LineaRepartoJpaEntity();
        entity.id = linea.id();
        entity.otId = linea.otId();
        entity.beneficiario = linea.beneficiario();
        entity.beneficiarioId = linea.beneficiarioId();
        entity.concepto = linea.concepto();
        entity.bruto = linea.bruto();
        entity.porcentajeComision = linea.porcentajeComision();
        entity.comision = linea.comision();
        entity.neto = linea.neto();
        entity.estado = linea.estado();
        entity.creadaEn = linea.creadaEn();
        return entity;
    }

    public LineaReparto toDomain() {
        return new LineaReparto(id, otId, beneficiario, beneficiarioId, concepto, bruto, porcentajeComision,
                comision, neto, estado, creadaEn);
    }
}
