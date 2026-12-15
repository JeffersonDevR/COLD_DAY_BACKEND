package com.sena.cold_day.core.modules.legal.infrastructure.api.controllers;

import java.util.List;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.sena.cold_day.core.modules.legal.domain.exception.ConsentimientoDesactualizadoException;
import com.sena.cold_day.core.modules.legal.domain.exception.DocumentoLegalNoEncontradoException;
import com.sena.cold_day.core.modules.legal.domain.exception.RolLegalInvalidoException;
import com.sena.cold_day.core.shared.errors.ApiError;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LegalControllerAdvice {

    @ExceptionHandler(ConsentimientoDesactualizadoException.class)
    ResponseEntity<ApiError> handleConsentimientoDesactualizado(ConsentimientoDesactualizadoException exception) {
        return ResponseEntity.status(HttpStatus.PRECONDITION_REQUIRED)
                .body(new ApiError(
                        HttpStatus.PRECONDITION_REQUIRED.value(),
                        "Debes aceptar la version vigente de los documentos legales obligatorios",
                        List.of("CONSENTIMIENTO_REQUERIDO")));
    }

    @ExceptionHandler(DocumentoLegalNoEncontradoException.class)
    ResponseEntity<ApiError> handleDocumentoNoEncontrado(DocumentoLegalNoEncontradoException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError(
                        HttpStatus.NOT_FOUND.value(),
                        "El documento legal solicitado no existe o no esta vigente",
                        List.of()));
    }

    @ExceptionHandler(RolLegalInvalidoException.class)
    ResponseEntity<ApiError> handleRolInvalido(RolLegalInvalidoException exception) {
        return ResponseEntity.badRequest()
                .body(new ApiError(
                        HttpStatus.BAD_REQUEST.value(),
                        "El rol indicado no tiene documentos legales configurados",
                        List.of()));
    }

    @RestControllerAdvice(assignableTypes = LegalController.class)
    static class LegalValidationAdvice {

        @ExceptionHandler(MethodArgumentNotValidException.class)
        ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception) {
            List<String> errors = exception.getBindingResult().getFieldErrors().stream()
                    .map(error -> error.getField() + " " + error.getDefaultMessage())
                    .toList();
            return ResponseEntity.badRequest().body(new ApiError(400, "Solicitud invalida", errors));
        }

        @ExceptionHandler(MethodArgumentTypeMismatchException.class)
        ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException exception) {
            return ResponseEntity.badRequest()
                    .body(new ApiError(400, "Parametro invalido", List.of("rol invalido")));
        }

        @ExceptionHandler(IllegalArgumentException.class)
        ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException exception) {
            return ResponseEntity.badRequest()
                    .body(new ApiError(400, "Solicitud invalida de consentimiento", List.of()));
        }
    }
}
