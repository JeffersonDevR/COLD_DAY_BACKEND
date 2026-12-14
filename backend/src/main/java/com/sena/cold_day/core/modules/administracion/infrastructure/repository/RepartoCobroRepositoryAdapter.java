package com.sena.cold_day.core.modules.administracion.infrastructure.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.LineaReparto;
import com.sena.cold_day.core.modules.administracion.domain.aggregates.RepartoCobro;
import com.sena.cold_day.core.modules.administracion.domain.repository.RepartoCobroRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoReparto;
import com.sena.cold_day.core.modules.administracion.infrastructure.persistence.LineaRepartoJpaEntity;
import com.sena.cold_day.core.modules.administracion.infrastructure.persistence.SpringDataLineaRepartoRepository;

/** Adaptador del reparto del cobro sobre {@code reparto_cobro_linea}. */
@Repository
public class RepartoCobroRepositoryAdapter implements RepartoCobroRepository {

    private final SpringDataLineaRepartoRepository repository;

    public RepartoCobroRepositoryAdapter(SpringDataLineaRepartoRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public void guardar(RepartoCobro reparto) {
        repository.saveAll(reparto.getLineas().stream().map(LineaRepartoJpaEntity::fromDomain).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<LineaReparto> buscarPorOt(UUID otId) {
        return repository.findByOtIdOrderByCreadaEnAscIdAsc(otId).stream().map(LineaRepartoJpaEntity::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public int actualizarEstadoPorOt(UUID otId, EstadoReparto esperado, EstadoReparto nuevo) {
        return repository.actualizarEstadoPorOt(otId, esperado, nuevo);
    }

    @Override
    @Transactional
    public int liberarRetenidosAnterioresA(Instant limite) {
        return repository.liberarAnterioresA(EstadoReparto.RETENIDO, EstadoReparto.LISTO_PARA_PAGO, limite);
    }
}
