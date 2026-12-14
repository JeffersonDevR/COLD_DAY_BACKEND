package com.sena.cold_day.core.modules.pagos.domain.exception;

public class WebhookInvalidoException extends RuntimeException {

    public WebhookInvalidoException(String message) {
        super(message);
    }
}
