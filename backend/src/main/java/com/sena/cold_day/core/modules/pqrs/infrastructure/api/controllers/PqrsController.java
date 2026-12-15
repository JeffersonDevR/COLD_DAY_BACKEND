package com.sena.cold_day.core.modules.pqrs.infrastructure.api.controllers;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sena.cold_day.core.modules.pqrs.application.usecases.ConsultarPqrsUseCase;
import com.sena.cold_day.core.modules.pqrs.application.usecases.RadicarPqrsUseCase;
import com.sena.cold_day.core.modules.pqrs.domain.aggregates.SolicitudPqrs;
import com.sena.cold_day.core.modules.pqrs.infrastructure.api.requests.RadicarPqrsApiRequest;
import com.sena.cold_day.core.modules.pqrs.infrastructure.api.responses.SolicitudPqrsApiResponse;
import com.sena.cold_day.core.shared.infrastructure.security.AuthenticatedUser;

import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/pqrs")
public class PqrsController {

    private final RadicarPqrsUseCase radicarPqrs;
    private final ConsultarPqrsUseCase consultarPqrs;

    public PqrsController(RadicarPqrsUseCase radicarPqrs, ConsultarPqrsUseCase consultarPqrs) {
        this.radicarPqrs = radicarPqrs;
        this.consultarPqrs = consultarPqrs;
    }

    @PermitAll
    @PostMapping
    public ResponseEntity<SolicitudPqrsApiResponse> radicar(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody RadicarPqrsApiRequest request) {
        Long usuarioId = principal != null ? principal.usuarioId().valor() : null;
        SolicitudPqrs creada = radicarPqrs.radicar(
                usuarioId, request.otId(), request.tipo(), request.descripcion());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SolicitudPqrsApiResponse.fromDomain(creada));
    }

    @PermitAll
    @GetMapping("/{numeroRadicado}")
    public SolicitudPqrsApiResponse consultar(@PathVariable String numeroRadicado) {
        return SolicitudPqrsApiResponse.fromDomain(consultarPqrs.consultar(numeroRadicado));
    }
}
