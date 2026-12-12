package com.sena.cold_day.core.modules.administracion.infrastructure.persistence;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SpringDataLineaRepartoRepository extends JpaRepository<LineaRepartoJpaEntity, UUID> {

    List<LineaRepartoJpaEntity> findByOtIdOrderByCreadaEnAscIdAsc(UUID otId);
}
