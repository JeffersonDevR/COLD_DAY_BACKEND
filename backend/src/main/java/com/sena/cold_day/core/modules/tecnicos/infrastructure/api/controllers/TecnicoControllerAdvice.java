package com.sena.cold_day.core.modules.tecnicos.infrastructure.api.controllers;

import java.util.List;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.sena.cold_day.core.shared.errors.ApiError;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.DocumentacionIncompletaException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.EspecialidadesRequeridasException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.NumeroIdentificacionDuplicadoException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.PerfilTecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.TecnicoAsignadoException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.TecnicoDuplicadoException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.TecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.TecnicoNoValidadoException;
import com.sena.cold_day.core.modules.usuarios.domain.exception.CorreoDuplicadoException;
import com.sena.cold_day.core.modules.usuarios.domain.exception.HabeasDataRequeridoException;
import com.sena.cold_day.core.modules.usuarios.domain.exception.PerfilNoAdquiribleException;
import com.sena.cold_day.core.modules.usuarios.domain.exception.UsuarioNoEncontradoException;

@RestControllerAdvice(assignableTypes = { TecnicoController.class, TecnicoArchivoController.class })
// Must outrank the global fallback for its own controller: both map
// DataIntegrityViolationException, and equal @Order resolution is arbitrary.
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TecnicoControllerAdvice {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception) {
        List<String> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage()).toList();
        return ResponseEntity.badRequest().body(new ApiError(400, "Solicitud invalida", errors));
    }

    @ExceptionHandler(TecnicoNoEncontradoException.class)
    ResponseEntity<ApiError> handleNotFound(TecnicoNoEncontradoException exception) {
        return error(HttpStatus.NOT_FOUND, exception);
    }

    /** The principal has no active technician profile (location endpoint). */
    @ExceptionHandler(PerfilTecnicoNoEncontradoException.class)
    ResponseEntity<ApiError> handlePerfilNotFound(PerfilTecnicoNoEncontradoException exception) {
        return error(HttpStatus.NOT_FOUND, exception);
    }

    @ExceptionHandler(NumeroIdentificacionDuplicadoException.class)
    ResponseEntity<ApiError> handleDuplicate(NumeroIdentificacionDuplicadoException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /** The principal already owns a technician profile (second-profile acquisition). */
    @ExceptionHandler(TecnicoDuplicadoException.class)
    ResponseEntity<ApiError> handleTecnicoDuplicado(TecnicoDuplicadoException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    @ExceptionHandler(CorreoDuplicadoException.class)
    ResponseEntity<ApiError> handleDuplicateCorreo(CorreoDuplicadoException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    @ExceptionHandler(HabeasDataRequeridoException.class)
    ResponseEntity<ApiError> handleHabeasData(HabeasDataRequeridoException exception) {
        return error(HttpStatus.BAD_REQUEST, exception);
    }

    @ExceptionHandler({ UsuarioNoEncontradoException.class })
    ResponseEntity<ApiError> handleUsuarioNotFound(RuntimeException exception) {
        return error(HttpStatus.NOT_FOUND, exception);
    }

    /** Not authenticated-enough-to-operate: 403, semantically distinct from 401. */
    @ExceptionHandler(TecnicoNoValidadoException.class)
    ResponseEntity<ApiError> handleNoValidado(TecnicoNoValidadoException exception) {
        return error(HttpStatus.FORBIDDEN, exception);
    }

    /**
     * A technician on an active order cannot change availability (RF-F1-05).
     * Mapped explicitly so the domain message reaches the client instead of the
     * exception being re-dispatched to /error and masked as 401.
     */
    @ExceptionHandler(TecnicoAsignadoException.class)
    ResponseEntity<ApiError> handleAsignado(TecnicoAsignadoException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    @ExceptionHandler(DocumentacionIncompletaException.class)
    ResponseEntity<ApiError> handleDocumentacion(DocumentacionIncompletaException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /** A self-service specialization edit cannot leave the technician with none. */
    @ExceptionHandler(EspecialidadesRequeridasException.class)
    ResponseEntity<ApiError> handleEspecialidadesRequeridas(EspecialidadesRequeridasException exception) {
        return error(HttpStatus.BAD_REQUEST, exception);
    }

    /** T4.3: solo el rol inicial TECNICO puede adoptar un perfil por su cuenta. */
    @ExceptionHandler(PerfilNoAdquiribleException.class)
    ResponseEntity<ApiError> handlePerfilNoAdquirible(PerfilNoAdquiribleException fallo) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, fallo);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException exception) {
        return error(HttpStatus.CONFLICT, new RuntimeException("Data integrity violation"));
    }

    /**
     * Ownership refused by the controller layer: 403. {@code @PreAuthorize}
     * denials never reach here (Spring Security handles those in the filter
     * chain), but a check performed inside the handler body throws from here and
     * would otherwise be re-dispatched to /error as a 500.
     */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException exception) {
        return error(HttpStatus.FORBIDDEN, exception);
    }

    private ResponseEntity<ApiError> error(HttpStatus status, RuntimeException exception) {
        return ResponseEntity.status(status).body(new ApiError(status.value(), exception.getMessage(), List.of()));
    }
}
