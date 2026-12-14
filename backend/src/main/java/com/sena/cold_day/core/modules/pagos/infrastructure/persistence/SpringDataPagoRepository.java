package com.sena.cold_day.core.modules.pagos.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataPagoRepository extends JpaRepository<PagoJpaEntity, UUID> {

    Optional<PagoJpaEntity> findByReferenciaExterna(String referenciaExterna);

    Optional<PagoJpaEntity> findByIdempotencyKey(String idempotencyKey);

    List<PagoJpaEntity> findByOtIdOrderByCreadoEnDesc(UUID otId);
}
