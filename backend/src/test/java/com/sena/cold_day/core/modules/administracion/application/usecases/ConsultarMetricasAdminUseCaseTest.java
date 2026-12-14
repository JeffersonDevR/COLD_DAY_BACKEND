package com.sena.cold_day.core.modules.administracion.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.administracion.domain.repository.DisputaRepository;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository.RecaudoPeriodo;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoDisputa;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;

class ConsultarMetricasAdminUseCaseTest {

    @Test
    void usaAgregacionesSqlEnLugarDeCargarTablasCompletas() {
        OtRepository otRepository = mock(OtRepository.class);
        TecnicoRepository tecnicoRepository = mock(TecnicoRepository.class);
        DisputaRepository disputaRepository = mock(DisputaRepository.class);
        LiquidacionRepository liquidacionRepository = mock(LiquidacionRepository.class);

        when(otRepository.resumenParaMetricas()).thenReturn(List.of());
        when(tecnicoRepository.findByActivoTrue()).thenReturn(List.of());
        when(disputaRepository.contarPorEstado(EstadoDisputa.ABIERTA)).thenReturn(3L);
        when(liquidacionRepository.contarPorEstado(EstadoLiquidacion.EN_VERIFICACION)).thenReturn(5L);
        when(liquidacionRepository.sumarRecaudoEntre(any(), any()))
                .thenReturn(new RecaudoPeriodo(new BigDecimal("450000.00"), new BigDecimal("67500.00")));

        var useCase = new ConsultarMetricasAdminUseCase(
                otRepository, tecnicoRepository, disputaRepository, liquidacionRepository);
        var res = useCase.consultar();

        assertThat(res.disputasAbiertas()).isEqualTo(3L);
        assertThat(res.liquidacionesPendientesVerificacion()).isEqualTo(5L);
        assertThat(res.totalRecaudoMesCop()).isEqualByComparingTo("450000.00");
        assertThat(res.comisionesMesCop()).isEqualByComparingTo("67500.00");

        verify(liquidacionRepository, never()).listarTodas();
        verify(disputaRepository, never()).buscarPorEstado(any());
        verify(liquidacionRepository, never()).buscarPorEstado(any());
    }
}
