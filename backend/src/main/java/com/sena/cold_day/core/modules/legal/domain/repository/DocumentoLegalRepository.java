package com.sena.cold_day.core.modules.legal.domain.repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.sena.cold_day.core.modules.legal.domain.aggregates.DocumentoLegal;
import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;

public interface DocumentoLegalRepository {

    DocumentoLegal guardar(DocumentoLegal documento);

    Optional<DocumentoLegal> buscarPorId(UUID id);

    List<DocumentoLegal> buscarPorIds(Set<UUID> ids);

    List<DocumentoLegal> buscarActivosPorTipos(Set<TipoDocumentoLegal> tipos);
}
