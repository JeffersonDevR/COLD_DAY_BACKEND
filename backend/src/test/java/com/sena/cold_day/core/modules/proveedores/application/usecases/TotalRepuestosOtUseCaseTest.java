package com.sena.cold_day.core.modules.proveedores.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.proveedores.domain.aggregates.RequerimientoInsumo;
import com.sena.cold_day.core.modules.proveedores.domain.exception.RepuestosSinPrecioException;
import com.sena.cold_day.core.modules.proveedores.domain.repository.RequerimientoInsumoRepository;
import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.EstadoRequerimiento;
import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.RequerimientoInsumoId;

/** El total de repuestos de una OT sale de los precios que aceptaron los proveedores. */
class TotalRepuestosOtUseCaseTest {

    private static final UUID OT_ID = UUID.randomUUID();
    private static final Instant AHORA = Instant.parse("2026-09-14T10:00:00Z");

    private final RequerimientoInsumoRepository repositorio = mock(RequerimientoInsumoRepository.class);
    private final TotalRepuestosOtUseCase useCase = new TotalRepuestosOtUseCase(repositorio,
            mock(com.sena.cold_day.core.modules.proveedores.domain.repository.OfertaInsumoRepository.class));

    @Test
    void sumaLosPreciosAceptadosEIgnoraLosQueNoTuvieronProveedor() {
        when(repositorio.buscarPorOt(OT_ID)).thenReturn(List.of(
                requerimiento(EstadoRequerimiento.ASIGNADO, "65000"),
                requerimiento(EstadoRequerimiento.ENTREGADO, "20000.50"),
                requerimiento(EstadoRequerimiento.SIN_PROVEEDOR, null)));

        assertThat(useCase.total(OT_ID)).isEqualByComparingTo("85000.50");
    }

    @Test
    void sinRequerimientosElTotalEsCero() {
        when(repositorio.buscarPorOt(OT_ID)).thenReturn(List.of());

        assertThat(useCase.total(OT_ID)).isEqualByComparingTo("0");
    }

    @Test
    void unPedidoTodaviaAbiertoImpideCalcularElTotal() {
        when(repositorio.buscarPorOt(OT_ID)).thenReturn(List.of(
                requerimiento(EstadoRequerimiento.ASIGNADO, "65000"),
                requerimiento(EstadoRequerimiento.SOLICITADO, null)));

        assertThatThrownBy(() -> useCase.total(OT_ID)).isInstanceOf(RepuestosSinPrecioException.class);
    }

    @Test
    void unaAsignacionSinPrecioImpideCalcularElTotal() {
        when(repositorio.buscarPorOt(OT_ID)).thenReturn(List.of(
                requerimiento(EstadoRequerimiento.DESPACHADO, null)));

        assertThatThrownBy(() -> useCase.total(OT_ID)).isInstanceOf(RepuestosSinPrecioException.class);
    }

    private static RequerimientoInsumo requerimiento(EstadoRequerimiento estado, String precio) {
        return RequerimientoInsumo.reconstituir(RequerimientoInsumoId.nueva(), OT_ID, UUID.randomUUID(), estado,
                null, List.of(), AHORA, AHORA.plusSeconds(600), null, null, null, null, 30, 2.0, AHORA, null,
                null, precio == null ? null : new BigDecimal(precio));
    }
}
