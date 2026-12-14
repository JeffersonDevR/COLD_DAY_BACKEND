package com.sena.cold_day.core.modules.pagos.infrastructure.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.repository.PagoRepository;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.PagoId;
import com.sena.cold_day.core.modules.pagos.infrastructure.persistence.PagoJpaEntity;
import com.sena.cold_day.core.modules.pagos.infrastructure.persistence.SpringDataPagoRepository;

@Repository
public class PagoRepositoryAdapter implements PagoRepository {

    private final SpringDataPagoRepository repository;

    public PagoRepositoryAdapter(SpringDataPagoRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public Pago save(Pago pago) {
        PagoJpaEntity entity = repository.findById(pago.getId().valor())
                .map(existing -> {
                    existing.applyFromDomain(pago);
                    return existing;
                })
                .orElseGet(() -> PagoJpaEntity.fromDomain(pago));
        return repository.saveAndFlush(entity).toDomain();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Pago> buscarPorId(PagoId id) {
        return repository.findById(id.valor()).map(PagoJpaEntity::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Pago> buscarPorReferenciaExterna(String referenciaExterna) {
        return repository.findByReferenciaExterna(referenciaExterna).map(PagoJpaEntity::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Pago> buscarPorIdempotencyKey(String idempotencyKey) {
        return repository.findByIdempotencyKey(idempotencyKey).map(PagoJpaEntity::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Pago> buscarPorOt(UUID otId) {
        return repository.findByOtIdOrderByCreadoEnDesc(otId).stream()
                .map(PagoJpaEntity::toDomain)
                .toList();
    }
}
