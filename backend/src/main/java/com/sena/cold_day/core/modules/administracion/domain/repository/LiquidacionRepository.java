package com.sena.cold_day.core.modules.administracion.domain.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;

/** Puerto de persistencia del agregado {@code Liquidacion} (RF-F1-23/24). */
public interface LiquidacionRepository {

    Liquidacion save(Liquidacion liquidacion);

    Optional<Liquidacion> buscarPorId(LiquidacionId id);

    Optional<Liquidacion> buscarPorOt(OtId otId);

    List<Liquidacion> buscarPorTecnico(TecnicoId tecnicoId);

    List<Liquidacion> buscarPorEstado(EstadoLiquidacion estado);

    /** ¿Tiene el tecnico alguna liquidacion que lo mantenga bloqueado? */
    boolean existeBloqueadoraPara(TecnicoId tecnicoId);

    List<Liquidacion> listarTodas();

    default List<Liquidacion> listarPaginadas(int page, int size) {
        List<Liquidacion> todas = listarTodas();
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 200);
        int from = Math.min(safePage * safeSize, todas.size());
        int to = Math.min(from + safeSize, todas.size());
        return todas.subList(from, to);
    }

    default long contarPorEstado(EstadoLiquidacion estado) {
        return buscarPorEstado(estado).size();
    }

    default RecaudoPeriodo sumarRecaudoEntre(Instant desde, Instant hasta) {
        BigDecimal recaudo = BigDecimal.ZERO;
        BigDecimal comisiones = BigDecimal.ZERO;
        for (Liquidacion liquidacion : listarTodas()) {
            Instant creada = liquidacion.getCreadaEn();
            if (creada == null || creada.isBefore(desde) || !creada.isBefore(hasta)) {
                continue;
            }
            if (liquidacion.getMontoCobrado() != null) {
                recaudo = recaudo.add(liquidacion.getMontoCobrado());
            }
            if (liquidacion.getValorComision() != null) {
                comisiones = comisiones.add(liquidacion.getValorComision());
            }
        }
        return new RecaudoPeriodo(recaudo, comisiones);
    }

    record RecaudoPeriodo(BigDecimal recaudo, BigDecimal comisiones) {
    }
}
