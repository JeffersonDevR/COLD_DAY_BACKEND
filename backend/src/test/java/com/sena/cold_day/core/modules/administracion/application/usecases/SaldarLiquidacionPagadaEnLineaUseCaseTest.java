package com.sena.cold_day.core.modules.administracion.application.usecases;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.repository.PagoRepository;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;

/** El cliente paga el saldo en linea despues del cierre: la deuda del tecnico se salda sola. */
@ExtendWith(MockitoExtension.class)
class SaldarLiquidacionPagadaEnLineaUseCaseTest {

    private static final Instant AHORA = Instant.parse("2026-12-18T10:00:00Z");
    private static final OtId OT = OtId.nueva();

    @Mock LiquidacionRepository liquidaciones;
    @Mock PagoRepository pagos;
    @Mock VerificarComprobanteUseCase verificar;
    @InjectMocks SaldarLiquidacionPagadaEnLineaUseCase useCase;

    @Test
    void saldaLaPendienteCuandoElSaldoEstaAprobado() {
        Liquidacion pendiente = liquidacion(EstadoLiquidacion.PENDIENTE_CONSIGNACION);
        when(liquidaciones.buscarPorOt(OT)).thenReturn(Optional.of(pendiente));
        when(pagos.buscarPorOt(OT.valor())).thenReturn(List.of(pago(TipoPago.SALDO, true)));

        useCase.saldarSiCorresponde(OT);

        verify(verificar).saldarPorPasarela(pendiente.getId());
    }

    @Test
    void noSaldaSiSoloSePagoLaVisitaOElSaldoSigueSinAprobar() {
        when(liquidaciones.buscarPorOt(OT))
                .thenReturn(Optional.of(liquidacion(EstadoLiquidacion.PENDIENTE_CONSIGNACION)));
        when(pagos.buscarPorOt(OT.valor()))
                .thenReturn(List.of(pago(TipoPago.VISITA, true), pago(TipoPago.SALDO, false)));

        useCase.saldarSiCorresponde(OT);

        verify(verificar, never()).saldarPorPasarela(any());
    }

    /** Un comprobante ya enviado lo decide una persona; una aprobada no se toca. */
    @Test
    void noTocaLasQueEstanEnVerificacionNiLasAprobadas() {
        for (EstadoLiquidacion estado : List.of(EstadoLiquidacion.EN_VERIFICACION, EstadoLiquidacion.APROBADA)) {
            when(liquidaciones.buscarPorOt(OT)).thenReturn(Optional.of(liquidacion(estado)));

            useCase.saldarSiCorresponde(OT);
        }

        verify(verificar, never()).saldarPorPasarela(any());
    }

    private static Liquidacion liquidacion(EstadoLiquidacion estado) {
        return Liquidacion.reconstituir(LiquidacionId.nueva(), OT, TecnicoId.nueva(), new BigDecimal("230000"),
                MedioPago.EFECTIVO, new BigDecimal("0.15"), new BigDecimal("34500"), estado, null, null, AHORA, null);
    }

    private static Pago pago(TipoPago tipo, boolean aprobado) {
        Pago pago = Pago.iniciar(OT.valor(), tipo, "WOMPI", "idem-" + tipo, new BigDecimal("1000"), AHORA);
        if (aprobado) {
            pago.aprobar(AHORA);
        }
        return pago;
    }
}
