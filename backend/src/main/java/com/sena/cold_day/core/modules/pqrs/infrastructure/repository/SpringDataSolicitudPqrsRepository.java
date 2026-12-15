package com.sena.cold_day.core.modules.pqrs.infrastructure.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.sena.cold_day.core.modules.pqrs.infrastructure.persistence.SolicitudPqrsJpaEntity;

public interface SpringDataSolicitudPqrsRepository extends JpaRepository<SolicitudPqrsJpaEntity, UUID> {

    Optional<SolicitudPqrsJpaEntity> findByNumeroRadicado(String numeroRadicado);

    @Query(value = "SELECT nextval('pqrs_radicado_seq')", nativeQuery = true)
    long siguienteSecuencia();
}
