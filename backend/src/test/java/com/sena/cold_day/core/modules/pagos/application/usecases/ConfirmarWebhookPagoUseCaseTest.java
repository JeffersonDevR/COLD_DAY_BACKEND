package com.sena.cold_day.core.modules.pagos.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.exception.WebhookInvalidoException;
import com.sena.cold_day.core.modules.pagos.domain.repository.PagoRepository;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.EstadoPago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;
import com.sena.cold_day.core.modules.pagos.infrastructure.gateway.SimuladorPasarelaPagoAdapter;

class ConfirmarWebhookPagoUseCaseTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-14T01:00:00Z"), ZoneOffset.UTC);
    private final SimuladorPasarelaPagoAdapter pasarela = new SimuladorPasarelaPagoAdapter("test-secret");

    @Test
    void apruebaConFirmaValidaYEsIdempotente() {
        PagoRepository repo = mock(PagoRepository.class);
        Pago pago = Pago.iniciar(UUID.randomUUID(), TipoPago.VISITA, "SIMULADO", "idem-1",
                new BigDecimal("30000.00"), clock.instant());
        pago.asignarReferenciaExterna("SIM-ref-1");

        when(repo.buscarPorReferenciaExterna("SIM-ref-1")).thenReturn(Optional.of(pago));
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        var useCase = new ConfirmarWebhookPagoUseCase(repo, pasarela, clock);
        long ts = 1700000000L;
        String firma = pasarela.firmar("SIM-ref-1", "APPROVED", new BigDecimal("30000.00"), "COP", ts);

        Pago aprobado = useCase.confirmar("SIM-ref-1", "APPROVED", new BigDecimal("30000.00"), "COP", ts, firma);
        assertThat(aprobado.getEstado()).isEqualTo(EstadoPago.APROBADO);

        // Segundo webhook duplicado sigue siendo idempotente
        Pago repetido = useCase.confirmar("SIM-ref-1", "APPROVED", new BigDecimal("30000.00"), "COP", ts, firma);
        assertThat(repetido.getEstado()).isEqualTo(EstadoPago.APROBADO);
    }

    @Test
    void rechazaFirmaInvalidaYMontoDistinto() {
        PagoRepository repo = mock(PagoRepository.class);
        Pago pago = Pago.iniciar(UUID.randomUUID(), TipoPago.SALDO, "SIMULADO", "idem-2",
                new BigDecimal("50000.00"), clock.instant());
        pago.asignarReferenciaExterna("SIM-ref-2");
        when(repo.buscarPorReferenciaExterna("SIM-ref-2")).thenReturn(Optional.of(pago));

        var useCase = new ConfirmarWebhookPagoUseCase(repo, pasarela, clock);
        long ts = 1700000000L;

        assertThatThrownBy(() -> useCase.confirmar("SIM-ref-2", "APPROVED", new BigDecimal("50000.00"), "COP", ts, "bad"))
                .isInstanceOf(WebhookInvalidoException.class);

        String firmaMontoDistinto = pasarela.firmar("SIM-ref-2", "APPROVED", new BigDecimal("10000.00"), "COP", ts);
        assertThatThrownBy(() -> useCase.confirmar("SIM-ref-2", "APPROVED", new BigDecimal("10000.00"), "COP", ts, firmaMontoDistinto))
                .isInstanceOf(WebhookInvalidoException.class);
    }
}
