package com.sena.cold_day.core.modules.pagos.infrastructure.api.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.sena.cold_day.core.modules.pagos.domain.exception.MontoPagoNoDisponibleException;
import com.sena.cold_day.core.modules.pagos.domain.exception.PagoNoEncontradoException;
import com.sena.cold_day.core.modules.pagos.domain.exception.WebhookInvalidoException;
import com.sena.cold_day.core.shared.errors.ApiError;

@RestControllerAdvice(assignableTypes = PagoController.class)
public class PagoControllerAdvice {

    @ExceptionHandler(WebhookInvalidoException.class)
    public ResponseEntity<ApiError> webhookInvalido() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new ApiError(401, "Webhook de pago invalido.", List.of()));
    }

    @ExceptionHandler(PagoNoEncontradoException.class)
    public ResponseEntity<ApiError> noEncontrado() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiError(404, "Pago no encontrado.", List.of()));
    }

    @ExceptionHandler(MontoPagoNoDisponibleException.class)
    public ResponseEntity<ApiError> montoNoDisponible() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError(409, "Esta orden aun no tiene un monto para cobrar.", List.of()));
    }
}
