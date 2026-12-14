package com.sena.cold_day.core.modules.ot.infrastructure.api.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.sena.cold_day.core.modules.clientes.domain.exception.ClienteNoEncontradoException;
import com.sena.cold_day.core.modules.ot.domain.exception.ActaInvalidaException;
import com.sena.cold_day.core.modules.ot.domain.exception.CalificacionInvalidaException;
import com.sena.cold_day.core.modules.ot.domain.exception.ConfirmarLlegadaInvalidaException;
import com.sena.cold_day.core.modules.ot.domain.exception.FirmaActaInvalidaException;
import com.sena.cold_day.core.modules.ot.domain.exception.MotivoRequeridoException;
import com.sena.cold_day.core.modules.ot.domain.exception.OtAccesoNoPermitidoException;
import com.sena.cold_day.core.modules.ot.domain.exception.OtNoEncontradoException;
import com.sena.cold_day.core.modules.ot.domain.exception.PagoVisitaInvalidoException;
import com.sena.cold_day.core.modules.ot.domain.exception.PresupuestoRepuestosException;
import com.sena.cold_day.core.modules.ot.domain.exception.SolicitudInsumosInvalidaException;
import com.sena.cold_day.core.modules.proveedores.domain.exception.RepuestosSinPrecioException;
import com.sena.cold_day.core.modules.ot.domain.exception.UbicacionDestinoInsumosException;
import com.sena.cold_day.core.modules.ot.domain.exception.TecnicoNoAsignadoException;
import com.sena.cold_day.core.modules.ot.domain.exception.TransicionOtInvalidaException;
import com.sena.cold_day.core.modules.ot.domain.exception.VisitaNoPagadaException;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.PerfilTecnicoNoEncontradoException;
import com.sena.cold_day.core.shared.errors.ApiError;

@RestControllerAdvice(assignableTypes = { OtController.class, TarifaController.class })
public class OtControllerAdvice {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException exception) {
        List<String> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage()).toList();
        return ResponseEntity.badRequest().body(new ApiError(400, "Solicitud invalida", errors));
    }

    /**
     * Ill-typed body (design "API Contracts": malformed input is a 400): an
     * insumo quantity that is not an integer cannot be bound at all, so it is a
     * canonical 400 and no diagnosis is recorded.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest()
                .body(new ApiError(400, "Solicitud invalida", List.of("cuerpo de la solicitud ilegible")));
    }

    /** The requested OT does not exist. */
    @ExceptionHandler(OtNoEncontradoException.class)
    ResponseEntity<ApiError> handleNotFound(OtNoEncontradoException exception) {
        return error(HttpStatus.NOT_FOUND, exception);
    }

    /** The authenticated principal has no client profile. */
    @ExceptionHandler(ClienteNoEncontradoException.class)
    ResponseEntity<ApiError> handleClienteNotFound(ClienteNoEncontradoException exception) {
        return error(HttpStatus.NOT_FOUND, exception);
    }

    /** The authenticated principal has no active technician profile. */
    @ExceptionHandler(PerfilTecnicoNoEncontradoException.class)
    ResponseEntity<ApiError> handlePerfilTecnicoNotFound(PerfilTecnicoNoEncontradoException exception) {
        return error(HttpStatus.NOT_FOUND, exception);
    }

    /** Illegal state-machine transition (design D1): conflict, state unchanged. */
    @ExceptionHandler(TransicionOtInvalidaException.class)
    ResponseEntity<ApiError> handleIllegalTransition(TransicionOtInvalidaException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /**
     * Parts requests are only raisable while the technician is bound to a
     * non-terminal OT (repuestos a posteriori, design D2): a conflict with the
     * OT lifecycle, and nothing is written.
     */
    @ExceptionHandler(SolicitudInsumosInvalidaException.class)
    ResponseEntity<ApiError> handleSolicitudInsumosInvalida(SolicitudInsumosInvalidaException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /** El presupuesto no esta en el punto que pide la accion (repuestos pendientes o no). */
    @ExceptionHandler(PresupuestoRepuestosException.class)
    ResponseEntity<ApiError> handlePresupuestoRepuestos(PresupuestoRepuestosException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /** Algun proveedor todavia no puso precio: no se completa el presupuesto. */
    @ExceptionHandler(RepuestosSinPrecioException.class)
    ResponseEntity<ApiError> handleRepuestosSinPrecio(RepuestosSinPrecioException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /** No OT or technician location to broadcast the parts request around: nothing is written. */
    @ExceptionHandler(UbicacionDestinoInsumosException.class)
    ResponseEntity<ApiError> handleUbicacionDestinoInsumos(UbicacionDestinoInsumosException exception) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, exception);
    }

    /** Authenticated but not the assigned technician / not the owning client. */
    @ExceptionHandler({ TecnicoNoAsignadoException.class, OtAccesoNoPermitidoException.class })
    ResponseEntity<ApiError> handleForbidden(RuntimeException exception) {
        return error(HttpStatus.FORBIDDEN, exception);
    }

    /** Cancellation without the mandatory reason. */
    @ExceptionHandler(MotivoRequeridoException.class)
    ResponseEntity<ApiError> handleMotivoRequerido(MotivoRequeridoException exception) {
        return error(HttpStatus.BAD_REQUEST, exception);
    }

    /** Illegal arrival confirmation: the OT is not EN_CAMINO or has no technician. */
    @ExceptionHandler(ConfirmarLlegadaInvalidaException.class)
    ResponseEntity<ApiError> handleConfirmarLlegadaInvalida(ConfirmarLlegadaInvalidaException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /** Illegal visit payment: already paid or the OT cannot be paid. */
    @ExceptionHandler(PagoVisitaInvalidoException.class)
    ResponseEntity<ApiError> handlePagoVisitaInvalido(PagoVisitaInvalidoException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /**
     * The visit fee is unpaid, so the assigned technician cannot start the
     * displacement (WS5/M6). A conflict with the payment state of the order:
     * 409 and the OT state does not advance.
     */
    @ExceptionHandler(VisitaNoPagadaException.class)
    ResponseEntity<ApiError> handleVisitaNoPagada(VisitaNoPagadaException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /** Illegal rating: not FINALIZADA, score out of range, no technician or already rated. */
    @ExceptionHandler(CalificacionInvalidaException.class)
    ResponseEntity<ApiError> handleCalificacionInvalida(CalificacionInvalidaException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /**
     * The warranty acta cannot be signed on this order: not FINALIZADA, or it
     * was already signed. A conflict with the state of the order, so 409 and
     * nothing is written.
     */
    @ExceptionHandler(ActaInvalidaException.class)
    ResponseEntity<ApiError> handleActaInvalida(ActaInvalidaException exception) {
        return error(HttpStatus.CONFLICT, exception);
    }

    /**
     * The signature payload itself is unusable: blank or oversized. A 400, not
     * a 409: the order state is irrelevant when the request body is wrong.
     * Oversized bodies are normally stopped earlier by
     * {@code @Size(max = Ot.MAX_FIRMA_ACTA_CHARS)}; this handler covers a caller
     * that reaches the aggregate directly.
     */
    @ExceptionHandler(FirmaActaInvalidaException.class)
    ResponseEntity<ApiError> handleFirmaActaInvalida(FirmaActaInvalidaException exception) {
        return error(HttpStatus.BAD_REQUEST, exception);
    }

    private ResponseEntity<ApiError> error(HttpStatus status, RuntimeException exception) {
        return ResponseEntity.status(status).body(new ApiError(status.value(), exception.getMessage(), List.of()));
    }
}
