package com.sena.cold_day.core.modules.legal.infrastructure.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sena.cold_day.core.modules.legal.infrastructure.persistence.ConsentimientoUsuarioJpaEntity;

public interface SpringDataConsentimientoUsuarioRepository
        extends JpaRepository<ConsentimientoUsuarioJpaEntity, UUID> {

    List<ConsentimientoUsuarioJpaEntity> findByUsuarioIdAndDocumentoLegalIdInOrderByFechaHoraUtcDesc(
            Long usuarioId, Collection<UUID> documentoLegalIds);
}
