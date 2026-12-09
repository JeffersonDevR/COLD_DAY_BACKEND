package com.sena.cold_day.core.modules.administracion.infrastructure.api.controllers;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.sena.cold_day.core.modules.administracion.application.usecases.AdjuntarArchivoComprobanteUseCase;
import com.sena.cold_day.core.modules.administracion.application.usecases.ObtenerArchivoComprobanteUseCase;
import com.sena.cold_day.core.modules.administracion.application.usecases.ObtenerMiArchivoComprobanteUseCase;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.administracion.infrastructure.api.responses.LiquidacionApiResponse;
import com.sena.cold_day.core.shared.domain.EnlaceArchivo;
import com.sena.cold_day.core.shared.infrastructure.security.AuthenticatedUser;
import com.sena.cold_day.core.shared.infrastructure.storage.ValidadorArchivo;

/** Archivo del comprobante de consignacion: lo sube el tecnico, lo abre contabilidad. */
@RestController
public class ComprobanteArchivoController {

    private final AdjuntarArchivoComprobanteUseCase adjuntar;
    private final ObtenerArchivoComprobanteUseCase obtener;
    private final ObtenerMiArchivoComprobanteUseCase obtenerMio;
    private final ValidadorArchivo validador;

    public ComprobanteArchivoController(AdjuntarArchivoComprobanteUseCase adjuntar,
            ObtenerArchivoComprobanteUseCase obtener, ObtenerMiArchivoComprobanteUseCase obtenerMio,
            ValidadorArchivo validador) {
        this.adjuntar = adjuntar;
        this.obtener = obtener;
        this.obtenerMio = obtenerMio;
        this.validador = validador;
    }

    @PostMapping(path = "/api/v1/liquidaciones/{id}/comprobante/archivo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('TECNICO')")
    public LiquidacionApiResponse subir(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable LiquidacionId id, @RequestPart("archivo") MultipartFile archivo) {
        return LiquidacionApiResponse.from(adjuntar.adjuntar(principal.usuarioId(), id, validador.validar(archivo)));
    }

    /** El tecnico asignado abre el comprobante de su propia consignacion. */
    @GetMapping("/api/v1/liquidaciones/{id}/comprobante/archivo")
    @PreAuthorize("hasRole('TECNICO')")
    public EnlaceArchivo verMio(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable LiquidacionId id) {
        return obtenerMio.obtener(principal.usuarioId(), id);
    }

    @GetMapping("/api/v1/admin/liquidaciones/{id}/comprobante/archivo")
    @PreAuthorize("hasAuthority('GESTIONAR_CONSIGNACIONES')")
    public EnlaceArchivo ver(@PathVariable LiquidacionId id) {
        return obtener.obtener(id);
    }
}
