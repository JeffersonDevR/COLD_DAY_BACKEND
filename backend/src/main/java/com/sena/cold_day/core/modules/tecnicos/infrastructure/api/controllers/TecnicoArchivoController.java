package com.sena.cold_day.core.modules.tecnicos.infrastructure.api.controllers;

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

import com.sena.cold_day.core.modules.tecnicos.application.usecases.AdjuntarArchivoDocumentoTecnicoUseCase;
import com.sena.cold_day.core.modules.tecnicos.application.usecases.ObtenerArchivoDocumentoTecnicoUseCase;
import com.sena.cold_day.core.modules.tecnicos.application.usecases.ObtenerMiArchivoDocumentoTecnicoUseCase;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.tecnicos.infrastructure.api.responses.DocumentoTecnicoApiResponse;
import com.sena.cold_day.core.shared.domain.EnlaceArchivo;
import com.sena.cold_day.core.shared.infrastructure.security.AuthenticatedUser;
import com.sena.cold_day.core.shared.infrastructure.storage.ValidadorArchivo;

/** Archivos de los documentos del tecnico: lo sube el dueno, lo abre quien valida documentacion. */
@RestController
@RequestMapping("/api/v1/tecnicos")
public class TecnicoArchivoController {

    private final AdjuntarArchivoDocumentoTecnicoUseCase adjuntar;
    private final ObtenerArchivoDocumentoTecnicoUseCase obtener;
    private final ObtenerMiArchivoDocumentoTecnicoUseCase obtenerMio;
    private final ValidadorArchivo validador;

    public TecnicoArchivoController(AdjuntarArchivoDocumentoTecnicoUseCase adjuntar,
            ObtenerArchivoDocumentoTecnicoUseCase obtener, ObtenerMiArchivoDocumentoTecnicoUseCase obtenerMio,
            ValidadorArchivo validador) {
        this.adjuntar = adjuntar;
        this.obtener = obtener;
        this.obtenerMio = obtenerMio;
        this.validador = validador;
    }

    @PostMapping(path = "/me/documentos/{docId}/archivo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('TECNICO')")
    public DocumentoTecnicoApiResponse subir(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable Long docId, @RequestPart("archivo") MultipartFile archivo) {
        return DocumentoTecnicoApiResponse.from(
                adjuntar.adjuntar(principal.usuarioId(), docId, validador.validar(archivo)));
    }

    /** El tecnico abre el archivo de su propio documento. Se declara antes que la ruta por id: «me» gana. */
    @GetMapping("/me/documentos/{docId}/archivo")
    @PreAuthorize("hasRole('TECNICO')")
    public EnlaceArchivo verMio(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long docId) {
        return obtenerMio.obtener(principal.usuarioId(), docId);
    }

    @GetMapping("/{id}/documentos/{docId}/archivo")
    @PreAuthorize("hasAuthority('VALIDAR_DOCUMENTACION')")
    public EnlaceArchivo ver(@PathVariable TecnicoId id, @PathVariable Long docId) {
        return obtener.obtener(id, docId);
    }
}
