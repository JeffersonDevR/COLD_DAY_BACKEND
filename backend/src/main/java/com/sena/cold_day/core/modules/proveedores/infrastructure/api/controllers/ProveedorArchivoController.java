package com.sena.cold_day.core.modules.proveedores.infrastructure.api.controllers;

import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.sena.cold_day.core.modules.proveedores.application.usecases.AdjuntarArchivoDocumentoProveedorUseCase;
import com.sena.cold_day.core.modules.proveedores.application.usecases.ObtenerArchivoDocumentoProveedorUseCase;
import com.sena.cold_day.core.modules.proveedores.application.usecases.ObtenerMiArchivoDocumentoProveedorUseCase;
import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.ProveedorId;
import com.sena.cold_day.core.modules.proveedores.infrastructure.api.responses.DocumentoProveedorApiResponse;
import com.sena.cold_day.core.shared.domain.EnlaceArchivo;
import com.sena.cold_day.core.shared.infrastructure.security.AuthenticatedUser;
import com.sena.cold_day.core.shared.infrastructure.storage.ValidadorArchivo;

/** Archivos de los documentos del proveedor: lo sube el dueno, lo abre quien valida documentacion. */
@RestController
@RequestMapping("/api/v1/proveedores")
public class ProveedorArchivoController {

    private final AdjuntarArchivoDocumentoProveedorUseCase adjuntar;
    private final ObtenerArchivoDocumentoProveedorUseCase obtener;
    private final ObtenerMiArchivoDocumentoProveedorUseCase obtenerMio;
    private final ValidadorArchivo validador;

    public ProveedorArchivoController(AdjuntarArchivoDocumentoProveedorUseCase adjuntar,
            ObtenerArchivoDocumentoProveedorUseCase obtener, ObtenerMiArchivoDocumentoProveedorUseCase obtenerMio,
            ValidadorArchivo validador) {
        this.adjuntar = adjuntar;
        this.obtener = obtener;
        this.obtenerMio = obtenerMio;
        this.validador = validador;
    }

    @PostMapping(path = "/me/documentos/{docId}/archivo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('PROVEEDOR')")
    public DocumentoProveedorApiResponse subir(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable Long docId, @RequestPart("archivo") MultipartFile archivo) {
        return DocumentoProveedorApiResponse.from(
                adjuntar.adjuntar(principal.usuarioId(), docId, validador.validar(archivo)));
    }

    /** El proveedor abre el archivo de su propio documento. */
    @GetMapping("/me/documentos/{docId}/archivo")
    @PreAuthorize("hasRole('PROVEEDOR')")
    public EnlaceArchivo verMio(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long docId) {
        return obtenerMio.obtener(principal.usuarioId(), docId);
    }

    @GetMapping("/{id}/documentos/{docId}/archivo")
    @PreAuthorize("hasAuthority('VALIDAR_DOCUMENTACION')")
    public EnlaceArchivo ver(@PathVariable UUID id, @PathVariable Long docId) {
        return obtener.obtener(ProveedorId.desde(id), docId);
    }
}
