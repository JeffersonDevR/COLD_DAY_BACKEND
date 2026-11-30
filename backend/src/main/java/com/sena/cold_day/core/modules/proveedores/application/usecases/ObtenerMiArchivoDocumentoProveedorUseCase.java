package com.sena.cold_day.core.modules.proveedores.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.proveedores.domain.aggregates.Proveedor;
import com.sena.cold_day.core.modules.proveedores.domain.repository.ProveedorRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.EnlaceArchivo;

/** El proveedor abre el archivo de uno de sus propios documentos (enlace temporal de 5 minutos). */
@Service
public class ObtenerMiArchivoDocumentoProveedorUseCase {

    private final ProveedorRepository proveedorRepository;
    private final ObtenerArchivoDocumentoProveedorUseCase obtener;

    public ObtenerMiArchivoDocumentoProveedorUseCase(ProveedorRepository proveedorRepository,
            ObtenerArchivoDocumentoProveedorUseCase obtener) {
        this.proveedorRepository = proveedorRepository;
        this.obtener = obtener;
    }

    @Transactional(readOnly = true)
    public EnlaceArchivo obtener(UsuarioId usuarioId, Long documentoId) {
        Proveedor proveedor = proveedorRepository.findByUsuarioId(usuarioId.valor())
                .orElseThrow(() -> new IllegalArgumentException("Perfil de proveedor no encontrado"));
        // Un documento ajeno, inexistente o sin archivo responde igual: 404, sin revelar si existe.
        return obtener.obtener(proveedor.getId(), documentoId);
    }
}
