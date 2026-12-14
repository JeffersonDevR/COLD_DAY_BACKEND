package com.sena.cold_day.core.modules.administracion.infrastructure.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.administracion.infrastructure.persistence.LiquidacionJpaEntity;
import com.sena.cold_day.core.modules.administracion.infrastructure.persistence.SpringDataLiquidacionRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;

@Repository
public class LiquidacionRepositoryAdapter implements LiquidacionRepository {

    private static final List<EstadoLiquidacion> ESTADOS_BLOQUEADORES = List.of(
            EstadoLiquidacion.PENDIENTE_CONSIGNACION,
            EstadoLiquidacion.EN_VERIFICACION,
            EstadoLiquidacion.RECHAZADA);

    private final SpringDataLiquidacionRepository repository;

    public LiquidacionRepositoryAdapter(SpringDataLiquidacionRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public Liquidacion save(Liquidacion liquidacion) {
        LiquidacionJpaEntity entity = liquidacion.getId() == null
                ? LiquidacionJpaEntity.fromDomain(liquidacion)
                : repository.findById(liquidacion.getId().valor())
                        .map(existing -> {
                            existing.applyFromDomain(liquidacion);
                            return existing;
                        })
                        .orElseGet(() -> LiquidacionJpaEntity.fromDomain(liquidacion));
        return repository.saveAndFlush(entity).toDomain();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Liquidacion> buscarPorId(LiquidacionId id) {
        return repository.findById(id.valor()).map(LiquidacionJpaEntity::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Liquidacion> buscarPorOt(OtId otId) {
        return repository.findByOtId(otId.valor()).map(LiquidacionJpaEntity::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Liquidacion> buscarPorTecnico(TecnicoId tecnicoId) {
        return repository.findByTecnicoId(tecnicoId.valor()).stream()
                .map(LiquidacionJpaEntity::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Liquidacion> buscarPorEstado(EstadoLiquidacion estado) {
        return repository.findByEstado(estado).stream()
                .map(LiquidacionJpaEntity::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existeBloqueadoraPara(TecnicoId tecnicoId) {
        return repository.existsByTecnicoIdAndEstadoIn(tecnicoId.valor(), ESTADOS_BLOQUEADORES);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Liquidacion> listarTodas() {
        return repository.findAll().stream().map(LiquidacionJpaEntity::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Liquidacion> listarPaginadas(int page, int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200),
                Sort.by(Sort.Direction.DESC, "creadaEn"));
        return repository.findAll(pageable).stream().map(LiquidacionJpaEntity::toDomain).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long contarPorEstado(EstadoLiquidacion estado) {
        return repository.countByEstado(estado);
    }

    @Override
    @Transactional(readOnly = true)
    public RecaudoPeriodo sumarRecaudoEntre(Instant desde, Instant hasta) {
        List<Object[]> filas = repository.sumarRecaudoEntre(desde, hasta);
        if (filas.isEmpty()) {
            return new RecaudoPeriodo(BigDecimal.ZERO, BigDecimal.ZERO);
        }
        Object[] fila = filas.get(0);
        return new RecaudoPeriodo(aBigDecimal(fila[0]), aBigDecimal(fila[1]));
    }

    private static BigDecimal aBigDecimal(Object valor) {
        if (valor instanceof BigDecimal bd) {
            return bd;
        }
        if (valor instanceof Number n) {
            return BigDecimal.valueOf(n.doubleValue());
        }
        return BigDecimal.ZERO;
    }
}
