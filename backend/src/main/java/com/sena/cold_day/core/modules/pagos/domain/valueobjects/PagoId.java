package com.sena.cold_day.core.modules.pagos.domain.valueobjects;

import java.util.Objects;
import java.util.UUID;

public record PagoId(UUID valor) {

    public PagoId {
        Objects.requireNonNull(valor, "El id de pago es requerido");
    }

    public static PagoId nueva() {
        return new PagoId(UUID.randomUUID());
    }

    public static PagoId desde(UUID valor) {
        return new PagoId(valor);
    }
}
