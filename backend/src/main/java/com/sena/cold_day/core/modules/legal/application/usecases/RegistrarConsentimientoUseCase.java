package com.sena.cold_day.core.modules.legal.application.usecases;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.legal.application.dto.ConsentimientoItemCommand;
import com.sena.cold_day.core.modules.legal.domain.aggregates.DocumentoLegal;
import com.sena.cold_day.core.modules.legal.domain.entities.ConsentimientoUsuario;
import com.sena.cold_day.core.modules.legal.domain.exception.DocumentoLegalNoEncontradoException;
import com.sena.cold_day.core.modules.legal.domain.repository.ConsentimientoUsuarioRepository;
import com.sena.cold_day.core.modules.legal.domain.repository.DocumentoLegalRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

@Service
public class RegistrarConsentimientoUseCase {

    private final DocumentoLegalRepository documentoLegalRepository;
    private final ConsentimientoUsuarioRepository consentimientoRepository;
    private final Clock clock;

    public RegistrarConsentimientoUseCase(DocumentoLegalRepository documentoLegalRepository,
            ConsentimientoUsuarioRepository consentimientoRepository, Clock clock) {
        this.documentoLegalRepository = documentoLegalRepository;
        this.consentimientoRepository = consentimientoRepository;
        this.clock = clock;
    }

    @Transactional
    public List<ConsentimientoUsuario> registrar(UsuarioId usuarioId, Rol rol,
            List<ConsentimientoItemCommand> items, String ipOrigen, String userAgent, String dispositivoId) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("Debe enviar al menos un documento de consentimiento");
        }
        ObtenerDocumentosVigentesUseCase.tiposParaRol(rol);

        Set<UUID> ids = items.stream()
                .map(ConsentimientoItemCommand::documentoLegalId)
                .collect(Collectors.toSet());

        Map<UUID, DocumentoLegal> documentosPorId = documentoLegalRepository.buscarPorIds(ids).stream()
                .collect(Collectors.toMap(DocumentoLegal::getId, Function.identity()));

        Instant ahora = clock.instant();
        List<ConsentimientoUsuario> registrados = new ArrayList<>();

        for (ConsentimientoItemCommand item : items) {
            DocumentoLegal doc = documentosPorId.get(item.documentoLegalId());
            if (doc == null || !doc.isActivo()) {
                throw new DocumentoLegalNoEncontradoException(item.documentoLegalId());
            }
            if (!doc.getTipo().aplicaARol(rol)) {
                throw new IllegalArgumentException(
                        "El documento " + doc.getTipo() + " no aplica al rol " + rol.name());
            }
            if (doc.isObligatorio() && !item.aceptado()) {
                throw new IllegalArgumentException(
                        "El documento obligatorio " + doc.getTitulo() + " debe ser aceptado");
            }
            ConsentimientoUsuario consentimiento = ConsentimientoUsuario.registrar(
                    usuarioId.valor(), rol, doc.getId(), doc.getTipo(), doc.getVersion(),
                    item.aceptado(), ahora, ipOrigen, userAgent, dispositivoId);
            registrados.add(consentimientoRepository.guardar(consentimiento));
        }

        return registrados;
    }
}
