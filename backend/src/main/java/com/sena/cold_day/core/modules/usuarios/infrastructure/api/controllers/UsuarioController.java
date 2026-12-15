package com.sena.cold_day.core.modules.usuarios.infrastructure.api.controllers;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.sena.cold_day.core.shared.infrastructure.security.AuthenticatedUser;

import com.sena.cold_day.core.modules.usuarios.application.dto.TokenResponse;
import com.sena.cold_day.core.modules.usuarios.application.dto.UsuarioRequest;
import com.sena.cold_day.core.modules.usuarios.application.dto.UsuarioResponse;
import com.sena.cold_day.core.modules.usuarios.application.usecases.AutenticarUsuarioUseCase;
import com.sena.cold_day.core.modules.usuarios.application.usecases.RenovarSesionUseCase;
import com.sena.cold_day.core.modules.usuarios.application.usecases.ListarUsuariosUseCase;
import com.sena.cold_day.core.modules.usuarios.application.usecases.ObtenerMiPerfilUseCase;
import com.sena.cold_day.core.modules.usuarios.application.usecases.RecuperarContrasenaUseCase;
import com.sena.cold_day.core.modules.usuarios.application.usecases.RegistrarUsuarioUseCase;
import com.sena.cold_day.core.modules.usuarios.application.usecases.RestablecerContrasenaUseCase;
import com.sena.cold_day.core.modules.usuarios.application.usecases.SolicitarEliminacionCuentaUseCase;
import com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests.CredencialesApiRequest;
import com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests.EliminarCuentaApiRequest;
import com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests.RecuperarContrasenaApiRequest;
import com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests.RefreshApiRequest;
import com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests.RestablecerContrasenaApiRequest;
import com.sena.cold_day.core.modules.usuarios.infrastructure.api.requests.UsuarioApiRequest;
import com.sena.cold_day.core.modules.usuarios.infrastructure.api.responses.MiPerfilApiResponse;
import com.sena.cold_day.core.modules.usuarios.infrastructure.api.responses.UsuarioApiResponse;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;

import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/usuarios")
public class UsuarioController {

    private final RegistrarUsuarioUseCase registrar;
    private final AutenticarUsuarioUseCase autenticar;
    private final RenovarSesionUseCase renovarSesion;
    private final RecuperarContrasenaUseCase recuperar;
    private final RestablecerContrasenaUseCase restablecer;
    private final ListarUsuariosUseCase listarUsuarios;
    private final ObtenerMiPerfilUseCase obtenerMiPerfil;
    private final SolicitarEliminacionCuentaUseCase solicitarEliminacionCuenta;

    public UsuarioController(RegistrarUsuarioUseCase registrar, AutenticarUsuarioUseCase autenticar,
            RecuperarContrasenaUseCase recuperar, RestablecerContrasenaUseCase restablecer,
            ListarUsuariosUseCase listarUsuarios, ObtenerMiPerfilUseCase obtenerMiPerfil,
            RenovarSesionUseCase renovarSesion,
            SolicitarEliminacionCuentaUseCase solicitarEliminacionCuenta) {
        this.renovarSesion = renovarSesion;
        this.registrar = registrar;
        this.autenticar = autenticar;
        this.recuperar = recuperar;
        this.restablecer = restablecer;
        this.listarUsuarios = listarUsuarios;
        this.obtenerMiPerfil = obtenerMiPerfil;
        this.solicitarEliminacionCuenta = solicitarEliminacionCuenta;
    }

    /**
     * Roadmap B3: "who am I" for the native app. Authenticated read only — the
     * principal is never taken from the request (only an adjudicated JWT can
     * produce it) and the response carries the persisted identity plus the
     * cliente/tecnico/proveedor profile ids derived from the persisted rows.
     */
    @GetMapping("/me")
    public MiPerfilApiResponse miPerfil(@AuthenticationPrincipal AuthenticatedUser principal) {
        return MiPerfilApiResponse.from(obtenerMiPerfil.obtener(principal.usuarioId()));
    }

    /** Lista todos los usuarios del sistema (solo ADMINISTRADOR). */
    @GetMapping
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public List<UsuarioApiResponse> listar() {
        return listarUsuarios.listar().stream().map(UsuarioApiResponse::from).toList();
    }

    /**
     * Legacy generic registration entry point, kept only so existing clients do
     * not break.
     *
     * @deprecated This endpoint predates the modularisation of the system into
     *             {@code /api/v1/clientes}, {@code /api/v1/tecnicos}, etc., and it is
     *             {@code permitAll}, so it cannot be the way to choose a role:
     *             the role is no longer accepted from the client and the server
     *             always assigns the least-privilege role {@link Rol#CLIENTE}.
     *             Use {@code POST /api/v1/clientes} or {@code POST /api/v1/tecnicos}
     *             for the intended flow.
     */
    @Deprecated(forRemoval = true)
    @PostMapping
    public ResponseEntity<UsuarioApiResponse> crear(@Valid @RequestBody UsuarioApiRequest request) {
        UsuarioResponse response = registrar.registrar(toApplicationRequest(request));
        return ResponseEntity.created(URI.create("/api/v1/usuarios/" + response.id()))
                .body(UsuarioApiResponse.from(response));
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody CredencialesApiRequest request) {
        return autenticar.autenticar(request.email(), request.password());
    }

    /** Canjea un refresh token por un JWT nuevo y un refresh nuevo (rotacion). */
    // Publico: el refresh token ES la credencial (permitAll en SecurityConfig, con cupo en RateLimitFilter).
    @PermitAll
    @PostMapping("/refresh")
    public TokenResponse refrescar(@Valid @RequestBody RefreshApiRequest request) {
        return renovarSesion.renovar(request.refreshToken());
    }

    @PostMapping("/recuperar-contrasena")
    public ResponseEntity<Void> recuperarContrasena(@Valid @RequestBody RecuperarContrasenaApiRequest request) {
        recuperar.solicitar(request.email());
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/reset-contrasena")
    public ResponseEntity<Void> restablecerContrasena(@Valid @RequestBody RestablecerContrasenaApiRequest request) {
        restablecer.restablecer(request.token(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("isAuthenticated()")
    @DeleteMapping("/mi-cuenta")
    public ResponseEntity<Void> eliminarMiCuenta(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody EliminarCuentaApiRequest request) {
        solicitarEliminacionCuenta.eliminar(principal.usuarioId(), Boolean.TRUE.equals(request.confirmado()));
        return ResponseEntity.noContent().build();
    }

    /**
     * The role is assigned by the server, never taken from the request: this is
     * a {@code permitAll} endpoint, so accepting a client-supplied role would
     * allow self-registering as {@code ADMINISTRADOR}. Least privilege applies.
     */
    private UsuarioRequest toApplicationRequest(UsuarioApiRequest request) {
        return new UsuarioRequest(request.name(), request.email(), request.password(),
                request.phone(), request.photoUrl(), Rol.CLIENTE,
                Boolean.TRUE.equals(request.acceptsDataPolicy()));
    }
}
