package com.sena.cold_day.core.modules.proveedores.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.proveedores.domain.repository.DocumentoProveedorRepository;
import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.ProveedorId;
import com.sena.cold_day.core.shared.domain.ArchivoNoEncontradoException;
import com.sena.cold_day.core.shared.domain.EnlaceArchivo;
import com.sena.cold_day.core.shared.domain.GestorArchivos;

/** Quien valida documentacion abre el archivo de un documento con un enlace temporal. */
@Service
public class ObtenerArchivoDocumentoProveedorUseCase {

    private final DocumentoProveedorRepository documentoRepository;
    private final GestorArchivos gestor;

    public ObtenerArchivoDocumentoProveedorUseCase(DocumentoProveedorRepository documentoRepository,
            GestorArchivos gestor) {
        this.documentoRepository = documentoRepository;
        this.gestor = gestor;
    }

    @Transactional(readOnly = true)
    public EnlaceArchivo obtener(ProveedorId proveedorId, Long documentoId) {
        return documentoRepository.buscarPorId(documentoId)
                .filter(d -> d.proveedorId().equals(proveedorId) && d.tieneArchivo())
                .map(d -> gestor.enlace(d.archivo()))
                .orElseThrow(() -> new ArchivoNoEncontradoException("El documento no tiene archivo"));
    }
}
