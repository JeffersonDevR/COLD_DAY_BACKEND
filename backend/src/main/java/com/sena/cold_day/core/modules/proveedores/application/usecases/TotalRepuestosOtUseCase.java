package com.sena.cold_day.core.modules.proveedores.application.usecases;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.proveedores.domain.aggregates.RequerimientoInsumo;
import com.sena.cold_day.core.modules.proveedores.domain.exception.RepuestosSinPrecioException;
import com.sena.cold_day.core.modules.proveedores.domain.repository.OfertaInsumoRepository;
import com.sena.cold_day.core.modules.proveedores.domain.repository.RequerimientoInsumoRepository;
import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.EstadoRequerimiento;

/**
 * Total de repuestos de una orden: la suma de lo que cobran los proveedores que
 * aceptaron sus pedidos. Un pedido abierto o aceptado sin precio impide el
 * calculo; un pedido sin proveedor no suma (el tecnico usa repuesto propio).
 */
@Service
public class TotalRepuestosOtUseCase {

    /** Lo que cobra un proveedor por un pedido; {@code proveedorId} null si no se halla la oferta. */
    public record RepuestoCobrado(UUID proveedorId, BigDecimal precio) {
    }

    private final RequerimientoInsumoRepository requerimientos;
    private final OfertaInsumoRepository ofertas;

    public TotalRepuestosOtUseCase(RequerimientoInsumoRepository requerimientos, OfertaInsumoRepository ofertas) {
        this.requerimientos = requerimientos;
        this.ofertas = ofertas;
    }

    /**
     * Pedidos de la orden que ya tienen precio, con el proveedor que lo cobra.
     * Sirve para repartir el cobro; los pedidos sin precio no suman.
     */
    @Transactional(readOnly = true)
    public List<RepuestoCobrado> cobrados(UUID otId) {
        List<RepuestoCobrado> cobrados = new ArrayList<>();
        for (RequerimientoInsumo requerimiento : requerimientos.buscarPorOt(otId)) {
            if (requerimiento.getPrecioTotal() == null) {
                continue;
            }
            UUID proveedorId = ofertas.buscarAceptada(requerimiento.getId())
                    .map(oferta -> oferta.getProveedorId().valor()).orElse(null);
            cobrados.add(new RepuestoCobrado(proveedorId, requerimiento.getPrecioTotal()));
        }
        return cobrados;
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
