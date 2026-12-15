package com.sena.cold_day.core.modules.usuarios.infrastructure.api.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.sena.cold_day.core.modules.usuarios.domain.exception.CorreoDuplicadoException;
import com.sena.cold_day.core.modules.usuarios.domain.exception.CuentaNoEliminableException;
import com.sena.cold_day.core.modules.usuarios.domain.exception.CredencialesInvalidasException;
import com.sena.cold_day.core.modules.usuarios.domain.exception.HabeasDataRequeridoException;
import com.sena.cold_day.core.modules.usuarios.domain.exception.RolNoGestionableException;
import com.sena.cold_day.core.modules.usuarios.domain.exception.TokenRecuperacionInvalidoException;
import com.sena.cold_day.core.modules.usuarios.domain.exception.UsuarioNoEncontradoException;
import com.sena.cold_day.core.shared.errors.ApiError;

@RestControllerAdvice(assignableTypes = { UsuarioController.class, CuentasController.class })
public class UsuarioControllerAdvice {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception) {
        List<String> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage()).toList();
        return ResponseEntity.badRequest().body(new ApiError(400, "Solicitud invalida", errors));
    }

    @ExceptionHandler(UsuarioNoEncontradoException.class)
    ResponseEntity<ApiError> handleNotFound(UsuarioNoEncontradoException exception) {
        return error(HttpStatus.NOT_FOUND, exception);
    }

    @ExceptionHandler(CorreoDuplicadoException.class)
    ResponseEntity<ApiError> handleDuplicate(CorreoDuplicadoException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    @ExceptionHandler(RolNoGestionableException.class)
    ResponseEntity<ApiError> handleRolNoGestionable(RolNoGestionableException exception) {
        return error(HttpStatus.BAD_REQUEST, exception);
    }

    @ExceptionHandler(HabeasDataRequeridoException.class)
    ResponseEntity<ApiError> handleHabeasData(HabeasDataRequeridoException exception) {
        return error(HttpStatus.BAD_REQUEST, exception);
    }

    @ExceptionHandler(TokenRecuperacionInvalidoException.class)
    ResponseEntity<ApiError> handleTokenInvalido(TokenRecuperacionInvalidoException exception) {
        return error(HttpStatus.BAD_REQUEST, exception);
    }

    @ExceptionHandler(CredencialesInvalidasException.class)
    ResponseEntity<ApiError> handleUnauthorized(CredencialesInvalidasException exception) {
        return error(HttpStatus.UNAUTHORIZED, exception);
    }

    @ExceptionHandler(CuentaNoEliminableException.class)
    ResponseEntity<ApiError> handleCuentaNoEliminable(CuentaNoEliminableException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(
                        HttpStatus.CONFLICT.value(),
                        "No puedes eliminar tu cuenta mientras tengas ordenes, insumos, liquidaciones o disputas pendientes",
                        List.of("CUENTA_CON_OPERACIONES_ACTIVAS")));
    }

    private ResponseEntity<ApiError> error(HttpStatus status, RuntimeException exception) {
        return ResponseEntity.status(status).body(new ApiError(status.value(), exception.getMessage(), List.of()));
    }
}
