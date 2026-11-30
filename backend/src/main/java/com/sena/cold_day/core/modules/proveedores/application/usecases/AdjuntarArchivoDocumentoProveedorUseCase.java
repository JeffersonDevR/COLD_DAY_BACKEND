package com.sena.cold_day.core.modules.proveedores.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.proveedores.domain.aggregates.Proveedor;
import com.sena.cold_day.core.modules.proveedores.domain.entities.DocumentoProveedor;
import com.sena.cold_day.core.modules.proveedores.domain.repository.DocumentoProveedorRepository;
import com.sena.cold_day.core.modules.proveedores.domain.repository.ProveedorRepository;
import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.EstadoValidacionProveedor;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.ArchivoNoEncontradoException;
import com.sena.cold_day.core.shared.domain.ArchivoNoReemplazableException;
import com.sena.cold_day.core.shared.domain.ArchivoValidado;
import com.sena.cold_day.core.shared.domain.GestorArchivos;

/** El proveedor adjunta (o reemplaza) el archivo de uno de sus documentos. */
@Service
public class AdjuntarArchivoDocumentoProveedorUseCase {

    private final ProveedorRepository proveedorRepository;
    private final DocumentoProveedorRepository documentoRepository;
    private final GestorArchivos gestor;

    public AdjuntarArchivoDocumentoProveedorUseCase(ProveedorRepository proveedorRepository,
            DocumentoProveedorRepository documentoRepository, GestorArchivos gestor) {
        this.proveedorRepository = proveedorRepository;
        this.documentoRepository = documentoRepository;
        this.gestor = gestor;
    }

    @Transactional
    public DocumentoProveedor adjuntar(UsuarioId usuarioId, Long documentoId, ArchivoValidado archivo) {
        Proveedor proveedor = proveedorRepository.findByUsuarioId(usuarioId.valor())
                .orElseThrow(() -> new IllegalArgumentException("Perfil de proveedor no encontrado"));
        // Ajeno e inexistente responden igual: no se revela si el documento existe.
        DocumentoProveedor documento = documentoRepository.buscarPorId(documentoId)
                .filter(d -> d.proveedorId().equals(proveedor.getId()))
                .orElseThrow(() -> new ArchivoNoEncontradoException("Documento no encontrado"));
        if (documento.tieneArchivo() && proveedor.getEstadoValidacion() == EstadoValidacionProveedor.APROBADO) {
            throw new ArchivoNoReemplazableException(
                    "Tu cuenta ya esta aprobada: no puedes reemplazar este documento");
        }
        return documentoRepository.save(documento.conArchivo(
                gestor.guardar("documentos/proveedores/" + proveedor.getId().valor(), archivo)));
    }
}
