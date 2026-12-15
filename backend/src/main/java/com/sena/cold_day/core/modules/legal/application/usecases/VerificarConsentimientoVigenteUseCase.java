package com.sena.cold_day.core.modules.legal.application.usecases;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.legal.application.dto.EstadoConsentimientoResponse;
import com.sena.cold_day.core.modules.legal.domain.aggregates.DocumentoLegal;
import com.sena.cold_day.core.modules.legal.domain.entities.ConsentimientoUsuario;
import com.sena.cold_day.core.modules.legal.domain.exception.ConsentimientoDesactualizadoException;
import com.sena.cold_day.core.modules.legal.domain.repository.ConsentimientoUsuarioRepository;
import com.sena.cold_day.core.modules.legal.domain.repository.DocumentoLegalRepository;
import com.sena.cold_day.core.modules.legal.domain.valueobjects.TipoDocumentoLegal;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

@Service
public class VerificarConsentimientoVigenteUseCase {

    private final DocumentoLegalRepository documentoLegalRepository;
    private final ConsentimientoUsuarioRepository consentimientoRepository;

    public VerificarConsentimientoVigenteUseCase(DocumentoLegalRepository documentoLegalRepository,
            ConsentimientoUsuarioRepository consentimientoRepository) {
        this.documentoLegalRepository = documentoLegalRepository;
        this.consentimientoRepository = consentimientoRepository;
    }

    @Transactional(readOnly = true)
    public List<DocumentoLegal> obtenerPendientes(UsuarioId usuarioId, Rol rol) {
        if (rol != Rol.CLIENTE && rol != Rol.TECNICO && rol != Rol.PROVEEDOR) {
            return List.of();
        }
        Set<TipoDocumentoLegal> tipos = ObtenerDocumentosVigentesUseCase.tiposParaRol(rol);
        List<DocumentoLegal> obligatorios = documentoLegalRepository.buscarActivosPorTipos(tipos).stream()
                .filter(DocumentoLegal::isObligatorio)
                .toList();
        if (obligatorios.isEmpty()) {
            return List.of();
        }

        Set<UUID> docIds = obligatorios.stream().map(DocumentoLegal::getId).collect(Collectors.toSet());
        Map<UUID, ConsentimientoUsuario> ultimosPorDoc = consentimientoRepository
                .buscarUltimosPorUsuarioYDocumentos(usuarioId.valor(), docIds).stream()
                .collect(Collectors.toMap(
                        ConsentimientoUsuario::getDocumentoLegalId,
                        Function.identity(),
                        (a, b) -> a.getFechaHoraUtc().isAfter(b.getFechaHoraUtc()) ? a : b));

        return obligatorios.stream()
                .filter(doc -> {
                    ConsentimientoUsuario ultimo = ultimosPorDoc.get(doc.getId());
                    return ultimo == null || !ultimo.isAceptado();
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public EstadoConsentimientoResponse consultarEstado(UsuarioId usuarioId, Rol rol) {
        List<DocumentoLegal> pendientes = obtenerPendientes(usuarioId, rol);
        return new EstadoConsentimientoResponse(pendientes.isEmpty(), pendientes);
    }

    @Transactional(readOnly = true)
    public void verificar(UsuarioId usuarioId, Rol rol) {
        List<DocumentoLegal> pendientes = obtenerPendientes(usuarioId, rol);
        if (!pendientes.isEmpty()) {
            throw new ConsentimientoDesactualizadoException(
                    pendientes.stream().map(DocumentoLegal::getId).toList());
        }
    }
}
