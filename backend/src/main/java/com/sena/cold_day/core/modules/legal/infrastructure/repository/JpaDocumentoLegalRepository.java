package com.sena.cold_day.core.modules.legal.infrastructure.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.sena.cold_day.core.modules.legal.domain.aggregates.DocumentoLegal;
import com.sena.cold_day.core.modules.legal.domain.repository.DocumentoLegalRepository;
import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;
import com.sena.cold_day.core.modules.legal.infrastructure.persistence.DocumentoLegalJpaEntity;

@Repository
public class JpaDocumentoLegalRepository implements DocumentoLegalRepository {

    private final SpringDataDocumentoLegalRepository springData;

    public JpaDocumentoLegalRepository(SpringDataDocumentoLegalRepository springData) {
        this.springData = springData;
    }

    @Override
    public DocumentoLegal guardar(DocumentoLegal documento) {
        return springData.save(DocumentoLegalJpaEntity.fromDomain(documento)).toDomain();
    }

    @Override
    public Optional<DocumentoLegal> buscarPorId(UUID id) {
        return springData.findById(id).map(DocumentoLegalJpaEntity::toDomain);
    }

    @Override
    public List<DocumentoLegal> buscarPorIds(Set<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return springData.findByIdIn(ids).stream()
                .map(DocumentoLegalJpaEntity::toDomain)
                .toList();
    }

    @Override
    public List<DocumentoLegal> buscarActivosPorTipos(Set<TipoDocumentoLegal> tipos) {
        if (tipos == null || tipos.isEmpty()) {
            return List.of();
        }
        return springData.findByActivoTrueAndTipoInOrderByVigenteDesdeDesc(tipos).stream()
                .map(DocumentoLegalJpaEntity::toDomain)
                .toList();
    }
}
