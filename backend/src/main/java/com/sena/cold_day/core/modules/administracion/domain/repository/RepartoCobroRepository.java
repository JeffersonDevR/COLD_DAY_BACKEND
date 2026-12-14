package com.sena.cold_day.core.modules.administracion.domain.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.LineaReparto;
import com.sena.cold_day.core.modules.administracion.domain.aggregates.RepartoCobro;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoReparto;

/** Puerto del reparto del cobro retenido por la plataforma. */
public interface RepartoCobroRepository {

    void guardar(RepartoCobro reparto);

    List<LineaReparto> buscarPorOt(UUID otId);

    default int actualizarEstadoPorOt(UUID otId, EstadoReparto esperado, EstadoReparto nuevo) {
        return 0;
    }

    default int liberarRetenidosAnterioresA(Instant limite) {
        return 0;
    }
}
