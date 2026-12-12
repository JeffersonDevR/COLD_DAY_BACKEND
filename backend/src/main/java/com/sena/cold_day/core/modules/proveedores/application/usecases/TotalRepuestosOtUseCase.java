package com.sena.cold_day.core.modules.proveedores.application.usecases;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.proveedores.domain.aggregates.RequerimientoInsumo;
import com.sena.cold_day.core.modules.proveedores.domain.exception.RepuestosSinPrecioException;
import com.sena.cold_day.core.modules.proveedores.domain.repository.RequerimientoInsumoRepository;
import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.EstadoRequerimiento;

/**
 * Total de repuestos de una orden: la suma de lo que cobran los proveedores que
 * aceptaron sus pedidos. Un pedido abierto o aceptado sin precio impide el
 * calculo; un pedido sin proveedor no suma (el tecnico usa repuesto propio).
 */
@Service
public class TotalRepuestosOtUseCase {

    private final RequerimientoInsumoRepository requerimientos;

    public TotalRepuestosOtUseCase(RequerimientoInsumoRepository requerimientos) {
        this.requerimientos = requerimientos;
    }

    @Transactional(readOnly = true)
    public BigDecimal total(UUID otId) {
        BigDecimal total = BigDecimal.ZERO;
        for (RequerimientoInsumo requerimiento : requerimientos.buscarPorOt(otId)) {
            EstadoRequerimiento estado = requerimiento.getEstado();
            if (estado == EstadoRequerimiento.SIN_PROVEEDOR) {
                continue;
            }
            if (estado == EstadoRequerimiento.SOLICITADO || requerimiento.getPrecioTotal() == null) {
                throw new RepuestosSinPrecioException();
            }
            total = total.add(requerimiento.getPrecioTotal());
        }
        return total;
    }
}
