package com.sena.cold_day.core.modules.legal.infrastructure.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;
import com.sena.cold_day.core.modules.legal.infrastructure.persistence.DocumentoLegalJpaEntity;

public interface SpringDataDocumentoLegalRepository extends JpaRepository<DocumentoLegalJpaEntity, UUID> {

    List<DocumentoLegalJpaEntity> findByActivoTrueAndTipoInOrderByVigenteDesdeDesc(
            Collection<TipoDocumentoLegal> tipos);

    List<DocumentoLegalJpaEntity> findByIdIn(Collection<UUID> ids);
}
