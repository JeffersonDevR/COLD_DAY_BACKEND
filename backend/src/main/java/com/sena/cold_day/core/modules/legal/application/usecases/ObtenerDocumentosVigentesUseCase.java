package com.sena.cold_day.core.modules.legal.application.usecases;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.legal.domain.aggregates.DocumentoLegal;
import com.sena.cold_day.core.modules.legal.domain.exception.RolLegalInvalidoException;
import com.sena.cold_day.core.modules.legal.domain.repository.DocumentoLegalRepository;
import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;

@Service
public class ObtenerDocumentosVigentesUseCase {

    private final DocumentoLegalRepository documentoLegalRepository;

    public ObtenerDocumentosVigentesUseCase(DocumentoLegalRepository documentoLegalRepository) {
        this.documentoLegalRepository = documentoLegalRepository;
    }

    @Transactional(readOnly = true)
    public List<DocumentoLegal> obtenerPorRol(Rol rol) {
        Set<TipoDocumentoLegal> tipos = tiposParaRol(rol);
        return documentoLegalRepository.buscarActivosPorTipos(tipos);
    }

    public static Set<TipoDocumentoLegal> tiposParaRol(Rol rol) {
        if (rol != Rol.CLIENTE && rol != Rol.TECNICO && rol != Rol.PROVEEDOR) {
            throw new RolLegalInvalidoException(rol);
        }
        Set<TipoDocumentoLegal> tipos = Arrays.stream(TipoDocumentoLegal.values())
                .filter(tipo -> tipo.aplicaARol(rol))
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(TipoDocumentoLegal.class)));
        return tipos;
    }
}
