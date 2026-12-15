package com.sena.cold_day.core.modules.legal.infrastructure.repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.sena.cold_day.core.modules.legal.domain.entities.ConsentimientoUsuario;
import com.sena.cold_day.core.modules.legal.domain.repository.ConsentimientoUsuarioRepository;
import com.sena.cold_day.core.modules.legal.infrastructure.persistence.ConsentimientoUsuarioJpaEntity;

@Repository
public class JpaConsentimientoUsuarioRepository implements ConsentimientoUsuarioRepository {

    private final SpringDataConsentimientoUsuarioRepository springData;

    public JpaConsentimientoUsuarioRepository(SpringDataConsentimientoUsuarioRepository springData) {
        this.springData = springData;
    }

    @Override
    public ConsentimientoUsuario guardar(ConsentimientoUsuario consentimiento) {
        return springData.save(ConsentimientoUsuarioJpaEntity.fromDomain(consentimiento)).toDomain();
    }

    @Override
    public List<ConsentimientoUsuario> buscarUltimosPorUsuarioYDocumentos(Long usuarioId, Set<UUID> documentoIds) {
        if (usuarioId == null || documentoIds == null || documentoIds.isEmpty()) {
            return List.of();
        }
        List<ConsentimientoUsuarioJpaEntity> registros = springData
                .findByUsuarioIdAndDocumentoLegalIdInOrderByFechaHoraUtcDesc(usuarioId, documentoIds);
        Map<UUID, ConsentimientoUsuario> ultimos = new LinkedHashMap<>();
        for (ConsentimientoUsuarioJpaEntity entity : registros) {
            ConsentimientoUsuario domain = entity.toDomain();
            ultimos.putIfAbsent(domain.getDocumentoLegalId(), domain);
        }
        return List.copyOf(ultimos.values());
    }
}
