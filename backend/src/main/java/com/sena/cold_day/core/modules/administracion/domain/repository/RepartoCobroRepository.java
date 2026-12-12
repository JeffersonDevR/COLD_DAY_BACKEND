package com.sena.cold_day.core.modules.administracion.domain.repository;

import java.util.List;
import java.util.UUID;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.LineaReparto;
import com.sena.cold_day.core.modules.administracion.domain.aggregates.RepartoCobro;

/** Puerto del reparto del cobro retenido por la plataforma. */
public interface RepartoCobroRepository {

    void guardar(RepartoCobro reparto);

    List<LineaReparto> buscarPorOt(UUID otId);
}
