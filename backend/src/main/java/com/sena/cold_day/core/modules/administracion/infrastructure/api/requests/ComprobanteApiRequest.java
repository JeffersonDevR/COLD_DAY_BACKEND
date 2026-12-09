package com.sena.cold_day.core.modules.administracion.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Carga de la foto del comprobante de consignacion bancaria (RF-F1-24). */
public record ComprobanteApiRequest(
        @NotBlank @Size(max = 1000)
        // Es una referencia: un enlace se mostraria a contabilidad como recibo.
        @JsonAlias("comprobanteUrl") @Pattern(regexp = "(?s)^(?!.*://).*$", message = "Escribe el numero de referencia, no un enlace") String receiptUrl) {

    public ComprobanteApiRequest {
        receiptUrl = TextoPlano.limpiar(receiptUrl);
    }
}
