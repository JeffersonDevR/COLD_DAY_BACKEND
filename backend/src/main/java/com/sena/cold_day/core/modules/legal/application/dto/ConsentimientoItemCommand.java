package com.sena.cold_day.core.modules.legal.application.dto;

import java.util.UUID;

public record ConsentimientoItemCommand(UUID documentoLegalId, boolean aceptado) {
}
