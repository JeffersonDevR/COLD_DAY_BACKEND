package com.sena.cold_day.core.modules.tecnicos.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.entities.DocumentoTecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.PerfilTecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.DocumentoTecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoValidacion;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.ArchivoNoEncontradoException;
import com.sena.cold_day.core.shared.domain.ArchivoNoReemplazableException;
import com.sena.cold_day.core.shared.domain.ArchivoValidado;
import com.sena.cold_day.core.shared.domain.GestorArchivos;

/** El tecnico adjunta (o reemplaza) el archivo de uno de sus documentos. */
@Service
public class AdjuntarArchivoDocumentoTecnicoUseCase {

    private final TecnicoRepository tecnicoRepository;
    private final DocumentoTecnicoRepository documentoRepository;
    private final GestorArchivos gestor;

    public AdjuntarArchivoDocumentoTecnicoUseCase(TecnicoRepository tecnicoRepository,
            DocumentoTecnicoRepository documentoRepository, GestorArchivos gestor) {
        this.tecnicoRepository = tecnicoRepository;
        this.documentoRepository = documentoRepository;
        this.gestor = gestor;
    }

    @Transactional
    public DocumentoTecnico adjuntar(UsuarioId usuarioId, Long documentoId, ArchivoValidado archivo) {
        Tecnico tecnico = tecnicoRepository.findByUsuarioIdAndActivoTrue(usuarioId.valor())
                .orElseThrow(() -> new PerfilTecnicoNoEncontradoException(usuarioId.valor()));
        // Ajeno e inexistente responden igual: no se revela si el documento existe.
        DocumentoTecnico documento = documentoRepository.buscarPorId(documentoId)
                .filter(d -> d.getTecnicoId().equals(tecnico.getId()))
                .orElseThrow(() -> new ArchivoNoEncontradoException("Documento no encontrado"));
        if (documento.tieneArchivo() && tecnico.getEstadoValidacion() == EstadoValidacion.APROBADO) {
            throw new ArchivoNoReemplazableException(
                    "Tu cuenta ya esta aprobada: no puedes reemplazar este documento");
        }
        documento.adjuntar(gestor.guardar("documentos/tecnicos/" + tecnico.getId().valor(), archivo));
        return documentoRepository.save(documento);
    }
}
