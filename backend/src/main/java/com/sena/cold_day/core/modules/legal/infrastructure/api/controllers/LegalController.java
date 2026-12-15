package com.sena.cold_day.core.modules.legal.infrastructure.api.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sena.cold_day.core.modules.legal.application.dto.ConsentimientoItemCommand;
import com.sena.cold_day.core.modules.legal.application.usecases.ObtenerDocumentosVigentesUseCase;
import com.sena.cold_day.core.modules.legal.application.usecases.RegistrarConsentimientoUseCase;
import com.sena.cold_day.core.modules.legal.application.usecases.VerificarConsentimientoVigenteUseCase;
import com.sena.cold_day.core.modules.legal.infrastructure.api.requests.RegistrarConsentimientosApiRequest;
import com.sena.cold_day.core.modules.legal.infrastructure.api.responses.ConsentimientoRegistradoApiResponse;
import com.sena.cold_day.core.modules.legal.infrastructure.api.responses.DocumentoLegalApiResponse;
import com.sena.cold_day.core.modules.legal.infrastructure.api.responses.EstadoConsentimientoApiResponse;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.shared.infrastructure.security.AuthenticatedUser;

import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/legal")
public class LegalController {

    private final ObtenerDocumentosVigentesUseCase obtenerDocumentosVigentes;
    private final VerificarConsentimientoVigenteUseCase verificarConsentimiento;
    private final RegistrarConsentimientoUseCase registrarConsentimiento;

    public LegalController(ObtenerDocumentosVigentesUseCase obtenerDocumentosVigentes,
            VerificarConsentimientoVigenteUseCase verificarConsentimiento,
            RegistrarConsentimientoUseCase registrarConsentimiento) {
        this.obtenerDocumentosVigentes = obtenerDocumentosVigentes;
        this.verificarConsentimiento = verificarConsentimiento;
        this.registrarConsentimiento = registrarConsentimiento;
    }

    @PermitAll
    @GetMapping("/documentos-vigentes")
    public List<DocumentoLegalApiResponse> documentosVigentes(@RequestParam Rol rol) {
        return obtenerDocumentosVigentes.obtenerPorRol(rol).stream()
                .map(DocumentoLegalApiResponse::fromDomain)
                .toList();
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/estado-consentimiento")
    public EstadoConsentimientoApiResponse estadoConsentimiento(@AuthenticationPrincipal AuthenticatedUser principal) {
        return EstadoConsentimientoApiResponse.from(
                verificarConsentimiento.consultarEstado(principal.usuarioId(), principal.rol()));
    }

    @PreAuthorize("isAuthenticated()")
    @PostMapping("/consentimientos")
    public ResponseEntity<List<ConsentimientoRegistradoApiResponse>> registrarConsentimientos(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody RegistrarConsentimientosApiRequest body,
            HttpServletRequest request) {
        List<ConsentimientoItemCommand> items = body.consentimientos().stream()
                .map(item -> new ConsentimientoItemCommand(item.documentoLegalId(), item.aceptado()))
                .toList();
        String ipOrigen = extraerIpOrigen(request);
        String userAgent = request.getHeader("User-Agent");

        List<ConsentimientoRegistradoApiResponse> respuesta = registrarConsentimiento
                .registrar(principal.usuarioId(), principal.rol(), items, ipOrigen, userAgent, body.dispositivoId())
                .stream()
                .map(ConsentimientoRegistradoApiResponse::fromDomain)
                .toList();
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    private static String extraerIpOrigen(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma >= 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr();
    }
}
