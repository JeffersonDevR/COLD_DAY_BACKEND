package com.sena.cold_day.core.modules.administracion.infrastructure.api.controllers;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sena.cold_day.core.modules.administracion.application.usecases.ConsultarMetricasAdminUseCase;
import com.sena.cold_day.core.modules.administracion.application.usecases.GestionarDisputaUseCase;
import com.sena.cold_day.core.modules.administracion.application.usecases.RevocarAprobacionUseCase;
import com.sena.cold_day.core.modules.administracion.application.usecases.VerificarComprobanteUseCase;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.DisputaId;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.administracion.infrastructure.api.requests.RechazoLiquidacionApiRequest;
import com.sena.cold_day.core.modules.administracion.infrastructure.api.requests.ResolverDisputaApiRequest;
import com.sena.cold_day.core.modules.administracion.infrastructure.api.responses.DisputaApiResponse;
import com.sena.cold_day.core.modules.administracion.infrastructure.api.responses.LiquidacionApiResponse;
import com.sena.cold_day.core.modules.administracion.infrastructure.api.responses.MetricasAdminApiResponse;
import com.sena.cold_day.core.modules.ot.application.usecases.ListarOtUseCase;
import com.sena.cold_day.core.modules.ot.infrastructure.api.responses.OtApiResponse;

import jakarta.validation.Valid;

/**
 * Modulo de administracion (CU-13, CU-15 / RF-F1-22/24/25): tablero de
 * monitoreo, conciliacion de consignaciones en efectivo y bandeja de disputas.
 * Cada endpoint pide su permiso; uno sin anotación propia queda solo para
 * {@code ADMINISTRADOR} por la anotación de clase.
 */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class AdminController {

    private final ConsultarMetricasAdminUseCase metricas;
    private final VerificarComprobanteUseCase comprobantes;
    private final GestionarDisputaUseCase disputas;
    private final ListarOtUseCase listarOts;
    private final RevocarAprobacionUseCase revocacion;

    public AdminController(ConsultarMetricasAdminUseCase metricas,
            VerificarComprobanteUseCase comprobantes, GestionarDisputaUseCase disputas,
            ListarOtUseCase listarOts, RevocarAprobacionUseCase revocacion) {
        this.metricas = metricas;
        this.comprobantes = comprobantes;
        this.disputas = disputas;
        this.listarOts = listarOts;
        this.revocacion = revocacion;
    }

    /** CU-15 / RF-F1-22: tablero con servicios, tecnicos, tiempos e incidencias. */
    @GetMapping("/metricas")
    @PreAuthorize("hasAuthority('VER_OPERACION')")
    public MetricasAdminApiResponse metricas() {
        return MetricasAdminApiResponse.from(metricas.consultar());
    }

    /** RF-F1-25: listado global de OTs para el monitoreo administrativo. */
    @GetMapping("/ot")
    @PreAuthorize("hasAuthority('VER_OPERACION')")
    public List<OtApiResponse> ots(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "100") int size) {
        return listarOts.listarTodas(page, size).stream()
                .map(resumen -> OtApiResponse.from(resumen.ot(), resumen.clienteNombre(), resumen.tecnicoNombre()))
                .toList();
    }

    /** CU-13: bandeja de comprobantes pendientes de verificacion. */
    @GetMapping("/liquidaciones/pendientes")
    @PreAuthorize("hasAuthority('GESTIONAR_CONSIGNACIONES')")
    public List<LiquidacionApiResponse> liquidacionesPendientes() {
        return comprobantes.listarPendientes().stream().map(LiquidacionApiResponse::from).toList();
    }

    /** Historial de liquidaciones para conciliacion de comisiones (paginado). */
    @GetMapping("/liquidaciones")
    @PreAuthorize("hasAuthority('GESTIONAR_CONSIGNACIONES')")
    public List<LiquidacionApiResponse> liquidaciones(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return comprobantes.listarTodas(page, size).stream().map(LiquidacionApiResponse::from).toList();
    }

    /** CU-13: aprueba el comprobante y desbloquea al tecnico de inmediato. */
    @PostMapping("/liquidaciones/{id}/aprobar")
    @PreAuthorize("hasAuthority('GESTIONAR_CONSIGNACIONES')")
    public LiquidacionApiResponse aprobar(@PathVariable LiquidacionId id) {
        return LiquidacionApiResponse.from(comprobantes.aprobar(id));
    }

    /** CU-13 (2a): rechaza el soporte con motivo; el tecnico sigue bloqueado. */
    @PostMapping("/liquidaciones/{id}/rechazar")
    @PreAuthorize("hasAuthority('GESTIONAR_CONSIGNACIONES')")
    public LiquidacionApiResponse rechazar(@PathVariable LiquidacionId id,
            @Valid @RequestBody RechazoLiquidacionApiRequest request) {
        return LiquidacionApiResponse.from(comprobantes.rechazar(id, request.reason()));
    }

    /** Retira una aprobación (automática o manual) y vuelve a bloquear al tecnico. */
    @PostMapping("/liquidaciones/{id}/revocar")
    @PreAuthorize("hasAuthority('GESTIONAR_CONSIGNACIONES')")
    public LiquidacionApiResponse revocar(@PathVariable LiquidacionId id,
            @Valid @RequestBody RechazoLiquidacionApiRequest request) {
        return LiquidacionApiResponse.from(revocacion.revocar(id, request.reason()));
    }

    /** RF-F1-25: bandeja de disputas abiertas para mediacion. */
    @GetMapping("/disputas/abiertas")
    @PreAuthorize("hasAuthority('GESTIONAR_DISPUTAS')")
    public List<DisputaApiResponse> disputasAbiertas() {
        return disputas.listarAbiertas().stream().map(DisputaApiResponse::from).toList();
    }

    /** RF-F1-25: historial de disputas para auditoria (paginado). */
    @GetMapping("/disputas")
    @PreAuthorize("hasAuthority('GESTIONAR_DISPUTAS')")
    public List<DisputaApiResponse> disputas(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return disputas.listarTodas(page, size).stream().map(DisputaApiResponse::from).toList();
    }

    /**
     * RF-F1-25: resuelve con acuerdo (FINALIZADA) o sin acuerdo (CANCELADA sin
     * cobro, motivo auditado).
     */
    @PostMapping("/disputas/{id}/resolver")
    @PreAuthorize("hasAuthority('GESTIONAR_DISPUTAS')")
    public ResponseEntity<DisputaApiResponse> resolver(@PathVariable DisputaId id,
            @Valid @RequestBody ResolverDisputaApiRequest request) {
        return ResponseEntity.ok(DisputaApiResponse.from(
                disputas.resolver(id, Boolean.TRUE.equals(request.withAgreement()),
                        request.resolution())));
    }
}
