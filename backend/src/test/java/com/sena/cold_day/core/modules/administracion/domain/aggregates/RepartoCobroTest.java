package com.sena.cold_day.core.modules.administracion.domain.aggregates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.administracion.domain.valueobjects.BeneficiarioReparto;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.ConceptoReparto;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoReparto;

/**
 * Reparto del cobro de una orden: la plataforma retiene el total y de ahi sale
 * lo de cada parte. La comision de repuestos es aparte de la del tecnico.
 */
class RepartoCobroTest {

    private static final Instant AHORA = Instant.parse("2026-09-14T10:00:00Z");
    private static final UUID OT = UUID.randomUUID();
    private static final UUID TECNICO = UUID.randomUUID();
    private static final UUID PROVEEDOR = UUID.randomUUID();

    @Test
    void cadaParteRecibeSuBrutoMenosSuComisionYLaPlataformaLaSuma() {
        RepartoCobro reparto = RepartoCobro.calcular(OT, TECNICO, new BigDecimal("180000"),
                new BigDecimal("10000"), List.of(new RepartoCobro.RepuestoProveedor(PROVEEDOR,
                        new BigDecimal("40000"))),
                new BigDecimal("0.15"), new BigDecimal("0.10"), AHORA);

        assertThat(reparto.getLineas()).extracting(LineaReparto::beneficiario, LineaReparto::concepto)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(BeneficiarioReparto.TECNICO, ConceptoReparto.MANO_DE_OBRA),
                        org.assertj.core.groups.Tuple.tuple(BeneficiarioReparto.TECNICO,
                                ConceptoReparto.REPUESTOS_PROPIOS),
                        org.assertj.core.groups.Tuple.tuple(BeneficiarioReparto.PROVEEDOR,
                                ConceptoReparto.REPUESTOS_PROVEEDOR),
                        org.assertj.core.groups.Tuple.tuple(BeneficiarioReparto.PLATAFORMA, ConceptoReparto.COMISION));
        LineaReparto manoDeObra = reparto.getLineas().get(0);
        assertThat(manoDeObra.comision()).isEqualByComparingTo("27000");
        assertThat(manoDeObra.neto()).isEqualByComparingTo("153000");
        LineaReparto proveedor = reparto.getLineas().get(2);
        assertThat(proveedor.beneficiarioId()).isEqualTo(PROVEEDOR);
        assertThat(proveedor.comision()).isEqualByComparingTo("4000");
        assertThat(proveedor.neto()).isEqualByComparingTo("36000");
        assertThat(reparto.comisionPlataforma()).isEqualByComparingTo("32000");
        assertThat(reparto.getLineas()).allMatch(linea -> linea.estado() == EstadoReparto.RETENIDO);
    }

    @Test
    void conLosMismosPorcentajesLaComisionEsLaDeSiempreSobreElTotal() {
        RepartoCobro reparto = RepartoCobro.calcular(OT, TECNICO, new BigDecimal("180000"),
                new BigDecimal("50000"), List.of(), new BigDecimal("0.15"), new BigDecimal("0.15"), AHORA);

        assertThat(reparto.comisionPlataforma()).isEqualByComparingTo("34500");
    }

    @Test
    void sinRepuestosNoHayLineasDeRepuestos() {
        RepartoCobro reparto = RepartoCobro.calcular(OT, TECNICO, new BigDecimal("100000"), BigDecimal.ZERO,
                List.of(), new BigDecimal("0.15"), new BigDecimal("0.10"), AHORA);

        assertThat(reparto.getLineas()).extracting(LineaReparto::concepto)
                .containsExactly(ConceptoReparto.MANO_DE_OBRA, ConceptoReparto.COMISION);
    }

    @Test
    void unPorcentajeFueraDeRangoSeRechaza() {
        assertThatThrownBy(() -> RepartoCobro.calcular(OT, TECNICO, BigDecimal.TEN, BigDecimal.ZERO, List.of(),
                new BigDecimal("0.15"), new BigDecimal("1.5"), AHORA))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
