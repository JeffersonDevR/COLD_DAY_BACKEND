package com.sena.cold_day.core.modules.legal.domain.repository;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.sena.cold_day.core.modules.legal.domain.entities.ConsentimientoUsuario;

public interface ConsentimientoUsuarioRepository {

    ConsentimientoUsuario guardar(ConsentimientoUsuario consentimiento);

    List<ConsentimientoUsuario> buscarUltimosPorUsuarioYDocumentos(Long usuarioId, Set<UUID> documentoIds);
}
