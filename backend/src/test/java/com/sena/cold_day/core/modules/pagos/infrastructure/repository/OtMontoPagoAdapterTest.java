package com.sena.cold_day.core.modules.pagos.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.ot.application.usecases.EstimarTarifaUseCase;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.Presupuesto;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.TarifaEstimada;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.TarifaFuente;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;
import com.sena.cold_day.core.shared.domain.Point;

class OtMontoPagoAdapterTest {

    private static final Instant AHORA = Instant.parse("2026-12-17T10:00:00Z");
    private static final Point PUNTO = new Point(7.89, -72.50);

    private final OtRepository otRepository = mock(OtRepository.class);
    private final EstimarTarifaUseCase estimarTarifa = mock(EstimarTarifaUseCase.class);
    private final OtMontoPagoAdapter adapter = new OtMontoPagoAdapter(otRepository, estimarTarifa);
    private final UUID otId = UUID.randomUUID();

    private Ot ot(BigDecimal tarifaVisita, Presupuesto presupuesto, Instant visitaPagadaEn) {
        Ot ot = mock(Ot.class);
        when(ot.getTarifaVisita()).thenReturn(tarifaVisita);
        when(ot.getPresupuesto()).thenReturn(presupuesto);
        when(ot.getVisitaPagadaEn()).thenReturn(visitaPagadaEn);
        when(ot.getUbicacion()).thenReturn(PUNTO);
        when(otRepository.buscarPorId(OtId.desde(otId))).thenReturn(Optional.of(ot));
        return ot;
    }

    @Test
    void visitaUsaLaTarifaRegistradaEnLaOt() {
        ot(new BigDecimal("45000"), null, null);

        assertThat(adapter.montoPara(otId, TipoPago.VISITA)).contains(new BigDecimal("45000"));
    }

    @Test
    void visitaSinTarifaRegistradaUsaElEstimador() {
        ot(null, null, null);
        when(estimarTarifa.estimarPara(PUNTO)).thenReturn(Optional.of(
                new TarifaEstimada(3.0, TarifaFuente.LINEAL, 1, new BigDecimal("50000"), false)));

        assertThat(adapter.montoPara(otId, TipoPago.VISITA)).contains(new BigDecimal("50000"));
    }

    @Test
    void visitaFueraDeRangoNoTieneMonto() {
        ot(null, null, null);
        when(estimarTarifa.estimarPara(PUNTO)).thenReturn(Optional.of(
                new TarifaEstimada(90.0, TarifaFuente.LINEAL, null, null, true)));

        assertThat(adapter.montoPara(otId, TipoPago.VISITA)).isEmpty();
    }

    @Test
    void saldoConVisitaPagadaEsSoloElPresupuesto() {
        ot(new BigDecimal("40000"), new Presupuesto(new BigDecimal("80000"), new BigDecimal("20000"), AHORA), AHORA);

        assertThat(adapter.montoPara(otId, TipoPago.SALDO)).contains(new BigDecimal("100000"));
    }

    @Test
    void saldoConVisitaSinPagarSumaLaVisita() {
        ot(new BigDecimal("40000"), new Presupuesto(new BigDecimal("80000"), new BigDecimal("20000"), AHORA), null);

        assertThat(adapter.montoPara(otId, TipoPago.SALDO)).contains(new BigDecimal("140000"));
    }

    @Test
    void saldoSinPresupuestoNoTieneMonto() {
        ot(new BigDecimal("40000"), null, AHORA);

        assertThat(adapter.montoPara(otId, TipoPago.SALDO)).isEmpty();
    }

    @Test
    void otInexistenteNoTieneMonto() {
        when(otRepository.buscarPorId(OtId.desde(otId))).thenReturn(Optional.empty());

        assertThat(adapter.montoPara(otId, TipoPago.VISITA)).isEmpty();
    }
}
