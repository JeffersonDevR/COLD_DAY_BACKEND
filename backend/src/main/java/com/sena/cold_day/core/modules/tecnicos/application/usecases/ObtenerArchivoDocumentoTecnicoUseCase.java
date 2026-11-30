package com.sena.cold_day.core.modules.tecnicos.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.tecnicos.domain.repository.DocumentoTecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.shared.domain.ArchivoNoEncontradoException;
import com.sena.cold_day.core.shared.domain.EnlaceArchivo;
import com.sena.cold_day.core.shared.domain.GestorArchivos;

/** Quien valida documentacion abre el archivo de un documento con un enlace temporal. */
@Service
public class ObtenerArchivoDocumentoTecnicoUseCase {

    private final DocumentoTecnicoRepository documentoRepository;
    private final GestorArchivos gestor;

    public ObtenerArchivoDocumentoTecnicoUseCase(DocumentoTecnicoRepository documentoRepository,
            GestorArchivos gestor) {
        this.documentoRepository = documentoRepository;
        this.gestor = gestor;
    }

    @Transactional(readOnly = true)
    public EnlaceArchivo obtener(TecnicoId tecnicoId, Long documentoId) {
        return documentoRepository.buscarPorId(documentoId)
                .filter(d -> d.getTecnicoId().equals(tecnicoId) && d.tieneArchivo())
                .map(d -> gestor.enlace(d.getArchivo()))
                .orElseThrow(() -> new ArchivoNoEncontradoException("El documento no tiene archivo"));
    }
}
