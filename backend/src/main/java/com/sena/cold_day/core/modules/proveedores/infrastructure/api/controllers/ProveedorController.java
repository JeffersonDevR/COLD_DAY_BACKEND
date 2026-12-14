package com.sena.cold_day.core.modules.proveedores.infrastructure.api.controllers;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.sena.cold_day.core.modules.proveedores.application.dto.ProveedorResponse;
import com.sena.cold_day.core.modules.proveedores.application.usecases.GestionarDocumentacionProveedorUseCase;
import com.sena.cold_day.core.modules.proveedores.application.usecases.GestionarMiPerfilProveedorUseCase;
import com.sena.cold_day.core.modules.proveedores.application.usecases.ListarIncumplimientosUseCase;
import com.sena.cold_day.core.modules.proveedores.application.usecases.ListarProveedoresUseCase;
import com.sena.cold_day.core.modules.proveedores.application.usecases.RegistrarProveedorUseCase;
import com.sena.cold_day.core.modules.proveedores.domain.entities.DocumentoProveedor;
import com.sena.cold_day.core.modules.proveedores.domain.valueobjects.ProveedorId;
import com.sena.cold_day.core.modules.proveedores.infrastructure.api.requests.DocumentoProveedorApiRequest;
import com.sena.cold_day.core.modules.proveedores.infrastructure.api.requests.MiPerfilProveedorApiRequest;
import com.sena.cold_day.core.modules.proveedores.infrastructure.api.requests.UbicacionProveedorApiRequest;
import com.sena.cold_day.core.modules.proveedores.infrastructure.api.requests.ProveedorApiRequest;
import com.sena.cold_day.core.modules.proveedores.infrastructure.api.requests.ValidacionProveedorApiRequest;
import com.sena.cold_day.core.modules.proveedores.infrastructure.api.responses.DocumentoProveedorApiResponse;
import com.sena.cold_day.core.modules.proveedores.infrastructure.api.responses.IncumplimientoApiResponse;
import com.sena.cold_day.core.modules.proveedores.infrastructure.api.responses.ProveedorApiResponse;
import com.sena.cold_day.core.shared.infrastructure.security.AutorizacionPropietario;
import com.sena.cold_day.core.shared.infrastructure.security.AuthenticatedUser;
import com.sena.cold_day.core.shared.infrastructure.security.SecurityConfig;

import jakarta.validation.Valid;

/**
 * Supplier surface. {@code POST /api/v1/proveedores} is the public self-registration
 * endpoint: an unauthenticated caller may create its own supplier, exactly like
 * clients ({@code POST /api/v1/clientes}) and technicians
 * ({@code POST /api/v1/tecnicos}) do. {@link SecurityConfig} carries the
 * {@code permitAll} matcher for it and {@code RutasPublicas} records the
 * decision, so the allowlist and the filter chain cannot drift apart.
 *
 * <p>Self-registration does not weaken the validation gate: the role is
 * server-derived ({@code Rol.PROVEEDOR} is applied inside
 * {@link RegistrarProveedorUseCase}, never read from the body) and the supplier
 * is born {@code PENDIENTE} because {@code Proveedor.crear} states it
 * explicitly. V8 exists precisely so no supplier takes an insumo order without
 * somebody ever validating its documentation, and {@code exigirValidado()} still
 * blocks every accept/reject/deliver until an administrator approves.
 *
 * <p>Every other endpoint here stays authenticated and role-gated with
 * {@code @PreAuthorize}: the roster is administrator-only, the validation
 * decision is an operator judgement a supplier can never make about itself, and
 * the {@code /me} documentation surface is the caller's own and nothing else.
 *
 * <p>{@link GestionarDocumentacionProveedorUseCase} existed with no HTTP surface,
 * which left every supplier permanently {@code PENDIENTE}: the aggregate gate
 * {@code exigirValidado()} was enforced on accepting, rejecting and delivering an
 * insumo, but nothing could ever move a supplier to {@code APROBADO}. These
 * endpoints are the missing half of that gate.
 */
@RestController
@RequestMapping("/api/v1/proveedores")
public class ProveedorController {

    private final RegistrarProveedorUseCase registrar;
    private final ListarProveedoresUseCase listarProveedores;
    private final GestionarDocumentacionProveedorUseCase documentacion;
    private final AutorizacionPropietario autorizacion;
    private final GestionarMiPerfilProveedorUseCase miPerfil;
    private final ListarIncumplimientosUseCase incumplimientos;

    @SuppressWarnings("java:S107") // Superficie REST cohesiva de /api/v1/proveedores; dividir rompería la cohesión por recurso.
    public ProveedorController(RegistrarProveedorUseCase registrar, ListarProveedoresUseCase listarProveedores,
            GestionarDocumentacionProveedorUseCase documentacion, AutorizacionPropietario autorizacion,
            GestionarMiPerfilProveedorUseCase miPerfil, ListarIncumplimientosUseCase incumplimientos) {
        this.incumplimientos = incumplimientos;
        this.miPerfil = miPerfil;
        this.registrar = registrar;
        this.listarProveedores = listarProveedores;
        this.documentacion = documentacion;
        this.autorizacion = autorizacion;
    }

    /**
     * Public self-registration, mirroring {@code POST /api/v1/clientes} and
     * {@code POST /api/v1/tecnicos}: no {@code @PreAuthorize} here, because the
     * caller IS the supplier and cannot reach any other supplier's data through
     * this endpoint.
     *
     * <p>{@link ProveedorApiRequest} deliberately declares no {@code rol} field:
     * {@link RegistrarProveedorUseCase} applies {@code Rol.PROVEEDOR} itself, so
     * a {@code rol} in the body is dropped as an unknown property and cannot
     * escalate the account to administrator. Same closure as
     * {@code POST /api/v1/usuarios}.
     */
    @PostMapping
    public ResponseEntity<ProveedorApiResponse> crear(@Valid @RequestBody ProveedorApiRequest request) {
        ProveedorResponse created = registrar.registrar(request.toApplicationRequest());
        return ResponseEntity.created(URI.create("/api/v1/proveedores/" + created.id()))
                .body(ProveedorApiResponse.from(created));
    }

    /** Perfil del proveedor autenticado; la identidad sale solo del principal. */
    @GetMapping("/me")
    @PreAuthorize("hasRole('PROVEEDOR')")
    public ProveedorApiResponse miPerfil(@AuthenticationPrincipal AuthenticatedUser principal) {
        return ProveedorApiResponse.from(miPerfil.obtener(principal.usuarioId()));
    }

    /** Completa razon social y NIT, que el registro ya no pide. */
    @PutMapping("/me/perfil")
    @PreAuthorize("hasRole('PROVEEDOR')")
    public ProveedorApiResponse completarMiPerfil(@AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody MiPerfilProveedorApiRequest request) {
        return ProveedorApiResponse.from(
                miPerfil.completarDatos(principal.usuarioId(), request.businessName(), request.taxId()));
    }

    /** El proveedor fija su ubicacion; sin ella no recibe solicitudes de insumos por radio. */
    @PutMapping("/me/ubicacion")
    @PreAuthorize("hasRole('PROVEEDOR')")
    public ProveedorApiResponse fijarMiUbicacion(@AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody UbicacionProveedorApiRequest request) {
        return ProveedorApiResponse.from(
                miPerfil.fijarUbicacion(principal.usuarioId(), request.latitude(), request.longitude()));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('VALIDAR_DOCUMENTACION')")
    public List<ProveedorApiResponse> listar(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return listarProveedores.listar(page, size).stream().map(ProveedorApiResponse::from).toList();
    }

    /**
     * The authenticated supplier's own documents. The supplier profile is
     * resolved from the principal, never from the path or body, so this can only
     * ever expose the caller's own documentation.
     */
    @GetMapping("/me/documentos")
    @PreAuthorize("hasRole('PROVEEDOR')")
    public List<DocumentoProveedorApiResponse> misDocumentos(@AuthenticationPrincipal AuthenticatedUser principal) {
        return documentacion.listarDocumentos(principal.usuarioId()).stream()
                .map(DocumentoProveedorApiResponse::from).toList();
    }

    /**
     * Registers a document for the authenticated supplier. Documents are
     * metadata-only declarations: there is no file, no upload and no storage, so
     * the request carries only the type and the expiry date.
     */
    @PostMapping("/me/documentos")
    @PreAuthorize("hasRole('PROVEEDOR')")
    public ResponseEntity<DocumentoProveedorApiResponse> registrarDocumento(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody DocumentoProveedorApiRequest request) {
        DocumentoProveedor documento = documentacion.registrarDocumento(principal.usuarioId(), request.type(),
                request.expiryDate());
        return ResponseEntity.created(URI.create("/api/v1/proveedores/me/documentos"))
                .body(DocumentoProveedorApiResponse.from(documento));
    }

    /** One supplier's documents: read by an administrator to decide, or by the owner. */
    @GetMapping("/{id}/documentos")
    @PreAuthorize("hasRole('PROVEEDOR') or hasAuthority('VALIDAR_DOCUMENTACION')")
    public List<DocumentoProveedorApiResponse> documentos(@AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable UUID id) {
        ProveedorId proveedorId = ProveedorId.desde(id);
        autorizacion.exigirProveedorOAuditorDocumental(principal, proveedorId);
        return documentacion.listarDocumentos(proveedorId).stream().map(DocumentoProveedorApiResponse::from).toList();
    }

    /**
     * The validation decision. Administrator only: whether a supplier's
     * documentation is sufficient is an operator judgement, never something a
     * supplier can decide about itself.
     */
    @PatchMapping("/{id}/validacion")
    @PreAuthorize("hasAuthority('VALIDAR_DOCUMENTACION')")
    public ResponseEntity<Void> validar(@PathVariable UUID id,
            @Valid @RequestBody ValidacionProveedorApiRequest request) {
        ProveedorId proveedorId = ProveedorId.desde(id);
        if (request.esAprobar()) {
            documentacion.aprobar(proveedorId);
        } else {
            documentacion.rechazar(proveedorId, request.reason());
        }
        return ResponseEntity.noContent().build();
    }

    /** Recorded ETA breaches (at most the 200 most recent). Read only: they carry no sanction. */
    @GetMapping("/incumplimientos")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<IncumplimientoApiResponse> incumplimientos() {
        return incumplimientos.listar().stream().map(IncumplimientoApiResponse::from).toList();
    }
}
