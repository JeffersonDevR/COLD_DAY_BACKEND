package com.sena.cold_day.core.modules.pagos.domain.aggregates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.pagos.domain.valueobjects.EstadoPago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;

class PagoTest {

    @Test
    void transicionaPendienteAprobadoReembolsado() {
        Instant t0 = Instant.parse("2026-12-14T01:00:00Z");
        Pago pago = Pago.iniciar(UUID.randomUUID(), TipoPago.VISITA, "SIMULADO", "idem-1",
                new BigDecimal("35000.00"), t0);

        assertThat(pago.getEstado()).isEqualTo(EstadoPago.PENDIENTE);
        pago.aprobar(t0.plusSeconds(5));
        assertThat(pago.getEstado()).isEqualTo(EstadoPago.APROBADO);

        pago.reembolsar(t0.plusSeconds(10));
        assertThat(pago.getEstado()).isEqualTo(EstadoPago.REEMBOLSADO);
    }

    @Test
    void rechazaMontoNoPositivoYTransicionInvalida() {
        Instant t0 = Instant.parse("2026-12-14T01:00:00Z");
        UUID otId = UUID.randomUUID();

        assertThatThrownBy(() -> Pago.iniciar(otId, TipoPago.SALDO, "SIMULADO", "idem-0",
                BigDecimal.ZERO, t0)).isInstanceOf(IllegalArgumentException.class);

        Pago pago = Pago.iniciar(otId, TipoPago.SALDO, "SIMULADO", "idem-2",
                new BigDecimal("120000.00"), t0);
        assertThatThrownBy(() -> pago.reembolsar(t0.plusSeconds(5)))
                .isInstanceOf(IllegalStateException.class);
    }
}
