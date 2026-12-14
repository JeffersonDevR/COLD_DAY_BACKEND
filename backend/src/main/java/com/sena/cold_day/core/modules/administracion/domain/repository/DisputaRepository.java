package com.sena.cold_day.core.modules.administracion.domain.repository;

import java.util.List;
import java.util.Optional;

import com.sena.cold_day.core.modules.administracion.domain.entities.Disputa;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.DisputaId;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoDisputa;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;

/** Puerto de persistencia de la mediacion administrativa (RF-F1-25). */
public interface DisputaRepository {

    Disputa save(Disputa disputa);

    Optional<Disputa> buscarPorId(DisputaId id);

    Optional<Disputa> buscarAbiertaPorOt(OtId otId);

    List<Disputa> buscarPorEstado(EstadoDisputa estado);

    default long contarPorEstado(EstadoDisputa estado) {
        return buscarPorEstado(estado).size();
    }

    List<Disputa> listarTodas();

    default List<Disputa> listarPaginadas(int page, int size) {
        List<Disputa> todas = listarTodas();
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 200);
        int from = Math.min(safePage * safeSize, todas.size());
        int to = Math.min(from + safeSize, todas.size());
        return todas.subList(from, to);
    }
}
