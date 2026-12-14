package com.sena.cold_day.core.modules.administracion.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;

public interface SpringDataLiquidacionRepository extends JpaRepository<LiquidacionJpaEntity, UUID> {

    Optional<LiquidacionJpaEntity> findByOtId(UUID otId);

    List<LiquidacionJpaEntity> findByTecnicoId(UUID tecnicoId);

    List<LiquidacionJpaEntity> findByEstado(EstadoLiquidacion estado);

    boolean existsByTecnicoIdAndEstadoIn(UUID tecnicoId, List<EstadoLiquidacion> estados);

    long countByEstado(EstadoLiquidacion estado);

    @Query("""
            SELECT COALESCE(SUM(l.montoCobrado), 0), COALESCE(SUM(l.valorComision), 0)
            FROM LiquidacionJpaEntity l
            WHERE l.creadaEn >= :desde AND l.creadaEn < :hasta
            """)
    List<Object[]> sumarRecaudoEntre(@Param("desde") Instant desde, @Param("hasta") Instant hasta);
}
