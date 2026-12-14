package com.sena.cold_day.core.modules.ot.infrastructure.api.requests;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.math.BigDecimal;
import java.util.List;

import com.sena.cold_day.core.shared.domain.TextoPlano;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Diagnosis + budget payload (RF-F1-11): the detected fault and the labor and
 * parts costs that make up the budget presented to the client, plus the optional
 * insumo lines the technician declares (spec disp.R1). The lines are optional:
 * zero insumos leave the diagnóstico flow unchanged and create no request.
 * {@code deferBudget} (opcional): con insumos, los repuestos esperan el precio de
 * los proveedores en vez de usar {@code partsCost}.
 */
public record DiagnosticoApiRequest(
        @JsonAlias("fallaDetectada") @NotBlank @Size(max = 1000) String detectedFault,
        @JsonAlias("observaciones") @Size(max = 1000) String notes,
        @JsonAlias("costoManoObra") @NotNull @DecimalMin("0.0") BigDecimal laborCost,
        @JsonAlias("costoRepuestos") @NotNull @DecimalMin("0.0") BigDecimal partsCost,
        @JsonAlias("insumos") @Valid List<InsumoLineaApiRequest> supplies,
        @JsonAlias("presupuestoDiferido") Boolean deferBudget) {

    public DiagnosticoApiRequest {
        detectedFault = TextoPlano.limpiar(detectedFault);
        notes = TextoPlano.limpiar(notes);
    }
}
