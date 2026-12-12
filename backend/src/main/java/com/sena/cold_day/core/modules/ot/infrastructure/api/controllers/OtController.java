package com.sena.cold_day.core.modules.ot.infrastructure.api.controllers;

import com.sena.cold_day.core.modules.ot.infrastructure.api.requests.FinalizarOtApiRequest;
import java.net.URI;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.sena.cold_day.core.modules.ot.application.dto.DiagnosticoRequest;
import com.sena.cold_day.core.modules.ot.application.dto.OtRequest;
import com.sena.cold_day.core.modules.ot.application.dto.OtResponse;
import com.sena.cold_day.core.modules.ot.application.usecases.AprobarPresupuestoUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.CalificarOtUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.CancelarOtUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.ConfirmarLlegadaUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.ConsultarOtUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.CompletarPresupuestoUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.CrearOtUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.FinalizarOtUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.IniciarDesplazamientoUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.ListarInsumosOtUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.NombresOtResolver;
import com.sena.cold_day.core.modules.ot.application.usecases.PagarVisitaUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.RechazarPresupuestoUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.RegistrarActaGarantiaUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.RegistrarDiagnosticoUseCase;
import com.sena.cold_day.core.modules.ot.application.usecases.SolicitarInsumosOtUseCase;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.ActorOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.ot.infrastructure.api.requests.CalificarOtApiRequest;
import com.sena.cold_day.core.modules.ot.infrastructure.api.requests.CancelarOtApiRequest;
import com.sena.cold_day.core.modules.ot.infrastructure.api.requests.CompletarPresupuestoApiRequest;
import com.sena.cold_day.core.modules.ot.infrastructure.api.requests.DiagnosticoApiRequest;
import com.sena.cold_day.core.modules.ot.infrastructure.api.requests.FirmarActaApiRequest;
import com.sena.cold_day.core.modules.ot.infrastructure.api.requests.InsumoLineaApiRequest;
import com.sena.cold_day.core.modules.ot.infrastructure.api.requests.InsumoSolicitudApiRequest;
import com.sena.cold_day.core.modules.ot.infrastructure.api.requests.OtApiRequest;
import com.sena.cold_day.core.modules.ot.infrastructure.api.requests.PagarVisitaApiRequest;
import com.sena.cold_day.core.modules.ot.infrastructure.api.requests.RechazoPresupuestoApiRequest;
import com.sena.cold_day.core.modules.ot.infrastructure.api.responses.ActaGarantiaApiResponse;
import com.sena.cold_day.core.modules.ot.infrastructure.api.responses.HistorialEstadoApiResponse;
import com.sena.cold_day.core.modules.ot.infrastructure.api.responses.OtApiResponse;
import com.sena.cold_day.core.modules.ot.infrastructure.api.responses.TecnicoUbicacionApiResponse;
import com.sena.cold_day.core.modules.proveedores.domain.aggregates.RequerimientoInsumo;
import com.sena.cold_day.core.modules.proveedores.infrastructure.api.responses.SolicitudInsumoApiResponse;
import com.sena.cold_day.core.shared.infrastructure.security.AutorizacionPropietario;
import com.sena.cold_day.core.shared.infrastructure.security.AuthenticatedUser;

import jakarta.validation.Valid;

/**
 * OT REST surface: creation/read/history (PR5), dispatch acceptance (PR6) and
 * the diagnosis/budget, approval/rejection, finalize and cancellation surface
 * (PR7), plus the arrival confirmation, visit payment and rating surface (PR8).
 * The state machine and the assigned-technician/client ownership guards are
 * enforced by the use cases.
 */
@RestController
@RequestMapping("/api/v1/ot")
public class OtController {

    private final CrearOtUseCase crear;
    private final ConsultarOtUseCase consultar;
    private final CancelarOtUseCase cancelar;
    private final IniciarDesplazamientoUseCase iniciarDesplazamiento;
    private final RegistrarDiagnosticoUseCase registrarDiagnostico;
    private final AprobarPresupuestoUseCase aprobarPresupuesto;
    private final RechazarPresupuestoUseCase rechazarPresupuesto;
    private final FinalizarOtUseCase finalizar;
    private final ConfirmarLlegadaUseCase confirmarLlegada;
    private final PagarVisitaUseCase pagarVisita;
    private final CalificarOtUseCase calificarOt;
    private final RegistrarActaGarantiaUseCase registrarActaGarantia;
    private final SolicitarInsumosOtUseCase solicitarInsumos;
    private final ListarInsumosOtUseCase listarInsumos;
    private final AutorizacionPropietario autorizacion;
    private final NombresOtResolver nombres;
    private final CompletarPresupuestoUseCase completarPresupuesto;

    @SuppressWarnings("java:S107") // Superficie REST cohesiva de OT (14 casos de uso del mismo agregado insumos incluidos). Dividir el controller romperia la cohesion por recurso /api/v1/ot; la alternativa Facade solo moveria los 14 params a otro ctor.
    public OtController(CrearOtUseCase crear, ConsultarOtUseCase consultar, CancelarOtUseCase cancelar,
            IniciarDesplazamientoUseCase iniciarDesplazamiento,
            RegistrarDiagnosticoUseCase registrarDiagnostico,
            AprobarPresupuestoUseCase aprobarPresupuesto,
            RechazarPresupuestoUseCase rechazarPresupuesto, FinalizarOtUseCase finalizar,
            ConfirmarLlegadaUseCase confirmarLlegada, PagarVisitaUseCase pagarVisita,
            CalificarOtUseCase calificarOt, RegistrarActaGarantiaUseCase registrarActaGarantia,
            SolicitarInsumosOtUseCase solicitarInsumos, ListarInsumosOtUseCase listarInsumos,
            AutorizacionPropietario autorizacion, NombresOtResolver nombres,
            CompletarPresupuestoUseCase completarPresupuesto) {
        this.completarPresupuesto = completarPresupuesto;
        this.crear = crear;
        this.consultar = consultar;
        this.cancelar = cancelar;
        this.iniciarDesplazamiento = iniciarDesplazamiento;
        this.registrarDiagnostico = registrarDiagnostico;
        this.aprobarPresupuesto = aprobarPresupuesto;
        this.rechazarPresupuesto = rechazarPresupuesto;
        this.finalizar = finalizar;
        this.confirmarLlegada = confirmarLlegada;
        this.pagarVisita = pagarVisita;
        this.calificarOt = calificarOt;
        this.registrarActaGarantia = registrarActaGarantia;
        this.solicitarInsumos = solicitarInsumos;
        this.listarInsumos = listarInsumos;
        this.autorizacion = autorizacion;
        this.nombres = nombres;
    }

    /**
     * The client/technician display names travel with the detail and mutation
     * responses too, not only with the listings: the same OT read from a list and
     * from {@code GET /api/v1/ot/{id}} must not disagree on who it belongs to.
     */
    private OtApiResponse conNombres(OtResponse ot) {
        return OtApiResponse.from(ot, nombres.nombreCliente(ot.clienteId()),
                nombres.nombreTecnico(ot.tecnicoId()), nombres.telefonoTecnico(ot.tecnicoId()));
    }

    /** The requester is resolved from the principal; all Phase-1 orders are urgent. */
    @PostMapping
    @PreAuthorize("hasAnyRole('CLIENTE','TECNICO')")
    public ResponseEntity<OtApiResponse> crear(@AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody OtApiRequest request) {
        OtResponse created = crear.crear(new OtRequest(request.serviceCategory(), request.faultDescription(),
                request.evidenceUrls(), request.address(), request.toPoint()), principal.usuarioId());
        return ResponseEntity.created(URI.create("/api/v1/ot/" + created.id().valor()))
                .body(conNombres(created));
    }

    /** Readable by the owning client, the assigned technician, or whoever audits operations. */
    @GetMapping("/{id}")
    public OtApiResponse consultar(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable OtId id) {
        OtResponse ot = consultar.consultar(id);
        autorizacion.exigirLectorDeOt(principal, ot);
        if (ot.tecnicoId() != null && autorizacion.esTecnicoDe(principal, ot.tecnicoId())) {
            return OtApiResponse.from(ot, nombres.nombreCliente(ot.clienteId()),
                    nombres.nombreTecnico(ot.tecnicoId()), nombres.telefonoTecnico(ot.tecnicoId()),
                    nombres.telefonoClienteEnAtencion(ot));
        }
        return conNombres(ot);
    }

    @GetMapping("/{id}/historial")
    public List<HistorialEstadoApiResponse> historial(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id) {
        OtResponse ot = consultar.consultar(id);
        autorizacion.exigirLectorDeOt(principal, ot);
        return consultar.historial(id).stream().map(HistorialEstadoApiResponse::from).toList();
    }

    /**
     * RF-F1-27: última ubicación reportada por el técnico asignado (seguimiento en vivo).
     * <p>
     * Treated as a privacy endpoint: it discloses the live GPS position of a
     * named technician, so it is restricted to the participants of the order
     * (owning client, assigned technician) and administrators.
     */
    @GetMapping("/{id}/tecnico-ubicacion")
    public TecnicoUbicacionApiResponse tecnicoUbicacion(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id) {
        OtResponse ot = consultar.consultar(id);
        autorizacion.exigirParticipanteOAdmin(principal, ot);
        return consultar.ubicacionTecnico(id)
                .map(TecnicoUbicacionApiResponse::de)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "El técnico asignado aún no reporta ubicación"));
    }

    /** RF-F1-10: the assigned technician starts the displacement. */
    @PostMapping("/{id}/iniciar-desplazamiento")
    @PreAuthorize("hasRole('TECNICO')")
    public OtApiResponse iniciarDesplazamiento(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id) {
        return conNombres(iniciarDesplazamiento.iniciar(principal.usuarioId(), id));
    }

    /**
     * RF-F1-11: the assigned technician records the fault and presents the
     * budget, optionally declaring insumo lines (spec disp.R1). The lines are
     * dispatched separately; zero insumos create no request and never fail.
     */
    @PostMapping("/{id}/diagnostico")
    @PreAuthorize("hasRole('TECNICO')")
    public OtApiResponse registrarDiagnostico(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id, @Valid @RequestBody DiagnosticoApiRequest request) {
        DiagnosticoRequest diagnostico = new DiagnosticoRequest(request.detectedFault(),
                request.notes(), request.laborCost(), request.partsCost(),
                request.supplies() == null ? List.of()
                        : request.supplies().stream().map(InsumoLineaApiRequest::toDomain).toList(),
                Boolean.TRUE.equals(request.deferBudget()));
        return conNombres(registrarDiagnostico.registrar(principal.usuarioId(), id, diagnostico));
    }

    /**
     * RF-2.4 "repuestos a posteriori": the assigned technician raises a parts
     * request once the OT is bound to him, reusing the same broadcast/vigencia
     * machinery the diagnóstico trigger uses (same {@code RequerimientoInsumo}
     * root, same offers, same {@code SIN_PROVEEDOR} branch). Allowed OT states:
     * ASIGNADA, EN_CAMINO, EN_DIAGNOSTICO, EN_REPARACION and DISPUTADA;
     * SOLICITADA/BUSCANDO_TECNICO have no bound technician, and FINALIZADA,
     * CANCELADA and SIN_TECNICOS_DISPONIBLES are terminal.
     *
     * <p>There is no single-request invariant: every accepted call creates a
     * new request row, which is exactly what makes the {@code SIN_PROVEEDOR}
     * branch retriable.
     */
    @PostMapping("/{id}/insumos")
    @PreAuthorize("hasRole('TECNICO')")
    public ResponseEntity<SolicitudInsumoApiResponse> solicitarInsumos(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id, @Valid @RequestBody InsumoSolicitudApiRequest request) {
        Optional<RequerimientoInsumo> creado = solicitarInsumos.solicitar(principal.usuarioId(), id,
                request.supplies().stream().map(InsumoLineaApiRequest::toDomain).toList(),
                request.notes());
        // Defensive: @NotEmpty on the request guarantees the delegate has lines.
        RequerimientoInsumo requerimiento = creado.orElseThrow(() -> new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Se requiere al menos un insumo"));
        return ResponseEntity.created(URI.create("/api/v1/ot/" + id.valor() + "/insumos"))
                .body(SolicitudInsumoApiResponse.from(requerimiento));
    }

    /**
     * Read side for the "Repuestos" screen (roadmap 2.4): every parts request
     * raised on this OT, newest first. No lifecycle condition: the technician
     * inspects the request history on a terminal order too. An OT without
     * requests yields an empty list, not an error.
     */
    @GetMapping("/{id}/insumos")
    @PreAuthorize("hasRole('TECNICO')")
    public List<SolicitudInsumoApiResponse> listarInsumos(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id) {
        return listarInsumos.listar(principal.usuarioId(), id).stream()
                .map(SolicitudInsumoApiResponse::from).toList();
    }

    /**
     * El tecnico asignado completa un presupuesto diferido: los repuestos son la
     * suma de los precios de los proveedores mas los repuestos propios.
     */
    @PostMapping("/{id}/presupuesto/repuestos")
    @PreAuthorize("hasRole('TECNICO')")
    public OtApiResponse completarPresupuesto(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id, @Valid @RequestBody(required = false) CompletarPresupuestoApiRequest request) {
        return conNombres(completarPresupuesto.completar(principal.usuarioId(), id,
                request == null ? null : request.ownParts()));
    }

    /** RF-F1-20: the owning client approves the budget ({@code EN_REPARACION}). */
    @PostMapping("/{id}/presupuesto/aprobar")
    @PreAuthorize("hasRole('CLIENTE')")
    public OtApiResponse aprobarPresupuesto(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id) {
        return conNombres(aprobarPresupuesto.aprobar(principal.usuarioId(), id));
    }

    /** RF-F1-20/D1: rejection terminates the OT as CANCELADA with the visit fee. */
    @PostMapping("/{id}/presupuesto/rechazar")
    @PreAuthorize("hasRole('CLIENTE')")
    public OtApiResponse rechazarPresupuesto(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id, @RequestBody(required = false) RechazoPresupuestoApiRequest request) {
        String razon = request == null ? null : request.reason();
        return conNombres(rechazarPresupuesto.rechazar(principal.usuarioId(), id, razon));
    }

    /** RF-F1-10: the assigned technician finishes the repair. */
    @PostMapping("/{id}/finalizar")
    @PreAuthorize("hasRole('TECNICO')")
    public OtApiResponse finalizar(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable OtId id,
            @Valid @RequestBody(required = false) FinalizarOtApiRequest request) {
        return conNombres(finalizar.finalizar(principal.usuarioId(), id,
                request == null ? null : request.paymentMethod()));
    }

    /**
     * RF-F1-21: cancellation with a mandatory reason, rejected once repair has
     * started. The owning client (free window) or the assigned technician may
     * cancel. A dual-role user that is both must send {@code actorRol} (design
     * D5 / M4); otherwise the actor is inferred from the OT's rows.
     */
    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAnyRole('CLIENTE','TECNICO')")
    public OtApiResponse cancelar(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable OtId id,
            @RequestBody(required = false) CancelarOtApiRequest request) {
        String razon = request == null ? null : request.reason();
        ActorOt actorRol = request == null ? null : request.actorRole();
        return conNombres(cancelar.cancelar(principal.usuarioId(), id, razon, actorRol));
    }

    /**
     * RF-F1-14: the assigned technician confirms arrival on site.
     *
     * <p>Deliberately bodyless. Arrival is a fact, not a transition (there is no
     * EN_LLEGADO state in SRS 5.2), so the only input is the authenticated
     * technician and the server clock; a request record would be an empty DTO.
     * Replaying the call is idempotent by design: the aggregate keeps the
     * original arrival instant instead of overwriting it.
     */
    @PostMapping("/{id}/llegada")
    @PreAuthorize("hasRole('TECNICO')")
    public OtApiResponse confirmarLlegada(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id) {
        autorizacion.exigirParticipanteOAdmin(principal, consultar.consultar(id));
        return conNombres(confirmarLlegada.confirmar(principal.usuarioId(), id));
    }

    /**
     * RF-F1-26: the owning client pays the visit fee. From {@code SOLICITADA}
     * the payment starts dispatch; from a budget-rejected {@code CANCELADA} it
     * reopens dispatch through the aggregate's guarded reopen. A second call is
     * a double charge and is rejected, not absorbed.
     */
    @PostMapping("/{id}/pagar-visita")
    @PreAuthorize("hasRole('CLIENTE')")
    public OtApiResponse pagarVisita(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id, @Valid @RequestBody PagarVisitaApiRequest request) {
        autorizacion.exigirParticipanteOAdmin(principal, consultar.consultar(id));
        return conNombres(pagarVisita.pagar(principal.usuarioId(), id, request.paymentMethod()));
    }

    /** RF-F1-15: the owning client rates the technician who served the order. */
    @PostMapping("/{id}/calificar")
    @PreAuthorize("hasRole('CLIENTE')")
    public OtApiResponse calificar(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable OtId id,
            @Valid @RequestBody CalificarOtApiRequest request) {
        autorizacion.exigirParticipanteOAdmin(principal, consultar.consultar(id));
        return conNombres(calificarOt.calificar(principal.usuarioId(), id, request.stars(),
                request.comment()));
    }

    /**
     * Signs the 90-day warranty acta on a FINALIZADA order with the signature
     * the client drew, and returns the server-issued verification code.
     *
     * <p>CLIENTE only: the acta is the consumer's own declaration of
     * conformity, so neither the technician who performed the work nor anyone
     * else signs on the client's behalf. Ownership is enforced through the
     * existing participant check, and the FINALIZADA precondition plus the
     * sign-once rule are validated inside the aggregate, not here.
     *
     * <p>This endpoint exists because the page that offers the acta used to
     * report success without persisting anything. A 2xx from here is the only
     * thing the UI is allowed to present as a generated acta.
     */
    @PostMapping("/{id}/acta")
    @PreAuthorize("hasRole('CLIENTE')")
    public ActaGarantiaApiResponse firmarActa(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable OtId id, @Valid @RequestBody FirmarActaApiRequest request) {
        autorizacion.exigirParticipanteOAdmin(principal, consultar.consultar(id));
        return ActaGarantiaApiResponse.from(
                registrarActaGarantia.registrar(principal.usuarioId(), id, request.signatureDataUrl()));
    }
}
