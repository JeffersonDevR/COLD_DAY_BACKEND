package com.sena.cold_day.core.modules.administracion.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoReparto;

public interface SpringDataLineaRepartoRepository extends JpaRepository<LineaRepartoJpaEntity, UUID> {

    List<LineaRepartoJpaEntity> findByOtIdOrderByCreadaEnAscIdAsc(UUID otId);

    @Modifying
    @Query("UPDATE LineaRepartoJpaEntity l SET l.estado = :nuevo WHERE l.otId = :otId AND l.estado = :esperado")
    int actualizarEstadoPorOt(@Param("otId") UUID otId,
            @Param("esperado") EstadoReparto esperado,
            @Param("nuevo") EstadoReparto nuevo);

    @Modifying
    @Query("UPDATE LineaRepartoJpaEntity l SET l.estado = :nuevo WHERE l.estado = :esperado AND l.creadaEn <= :limite")
    int liberarAnterioresA(@Param("esperado") EstadoReparto esperado,
            @Param("nuevo") EstadoReparto nuevo,
            @Param("limite") Instant limite);
}
