package com.sena.cold_day.core.modules.pagos.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.exception.MontoPagoNoDisponibleException;
import com.sena.cold_day.core.modules.pagos.domain.repository.PagoRepository;
import com.sena.cold_day.core.modules.pagos.domain.services.MontoPagoOtPort;
import com.sena.cold_day.core.modules.pagos.domain.services.PasarelaPagoPort;
import com.sena.cold_day.core.modules.pagos.domain.services.PasarelaPagoPort.IntencionPago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

class IniciarPagoUseCaseTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-17T10:00:00Z"), ZoneOffset.UTC);
    private final PagoRepository repo = mock(PagoRepository.class);
    private final PasarelaPagoPort pasarela = mock(PasarelaPagoPort.class);
    private final MontoPagoOtPort montos = mock(MontoPagoOtPort.class);
    private final IniciarPagoUseCase useCase = new IniciarPagoUseCase(repo, pasarela, clock, montos);

    @Test
    void cobraElMontoQueCalculaElServidorYNoElQueMandaLaApp() {
        UUID otId = UUID.randomUUID();
        when(repo.buscarPorIdempotencyKey("idem-1")).thenReturn(Optional.empty());
        when(montos.montoPara(otId, TipoPago.VISITA)).thenReturn(Optional.of(new BigDecimal("60000.00")));
        when(pasarela.nombreProveedor()).thenReturn("WOMPI");
        when(pasarela.crearIntencion(any(), eq(null))).thenReturn(new IntencionPago("CD-1", "https://checkout"));
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var respuesta = useCase.iniciar(otId, TipoPago.VISITA, new BigDecimal("1.00"), "idem-1", null);

        assertThat(respuesta.monto()).isEqualByComparingTo("60000.00");
        assertThat(respuesta.checkoutUrl()).isEqualTo("https://checkout");
    }

    @Test
    void sinMontoCalculableNoCreaElPago() {
        UUID otId = UUID.randomUUID();
        when(repo.buscarPorIdempotencyKey("idem-2")).thenReturn(Optional.empty());
        when(montos.montoPara(otId, TipoPago.SALDO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.iniciar(otId, TipoPago.SALDO, new BigDecimal("5000"), "idem-2", null))
                .isInstanceOf(MontoPagoNoDisponibleException.class);

        verify(repo, never()).save(any(Pago.class));
        verify(pasarela, never()).crearIntencion(any(), any());
    }
}
