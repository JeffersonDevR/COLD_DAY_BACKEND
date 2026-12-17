package com.sena.cold_day.core.modules.pagos.infrastructure.api.controllers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.sena.cold_day.core.modules.pagos.application.dto.PagoIniciadoResponse;
import com.sena.cold_day.core.modules.pagos.application.usecases.ConfirmarWebhookPagoUseCase;
import com.sena.cold_day.core.modules.pagos.application.usecases.IniciarPagoUseCase;
import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.exception.PagoNoEncontradoException;
import com.sena.cold_day.core.modules.pagos.domain.exception.WebhookInvalidoException;
import com.sena.cold_day.core.modules.pagos.domain.repository.PagoRepository;
import com.sena.cold_day.core.modules.pagos.domain.services.PasarelaPagoPort;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.PagoId;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;
import com.sena.cold_day.core.modules.pagos.infrastructure.gateway.SimuladorPasarelaPagoAdapter;
import com.sena.cold_day.core.modules.pagos.infrastructure.gateway.WompiPasarelaPagoAdapter;

import jakarta.annotation.security.PermitAll;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/pagos")
public class PagoController {

    private final IniciarPagoUseCase iniciarPago;
    private final ConfirmarWebhookPagoUseCase confirmarWebhook;
    private final PagoRepository pagoRepository;
    private final PasarelaPagoPort pasarela;
    private final ObjectMapper objectMapper;

    public PagoController(IniciarPagoUseCase iniciarPago, ConfirmarWebhookPagoUseCase confirmarWebhook,
            PagoRepository pagoRepository, PasarelaPagoPort pasarela, ObjectMapper objectMapper) {
        this.iniciarPago = iniciarPago;
        this.confirmarWebhook = confirmarWebhook;
        this.pagoRepository = pagoRepository;
        this.pasarela = pasarela;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/iniciar")
    @PreAuthorize("hasRole('CLIENTE')")
    public ResponseEntity<PagoIniciadoResponse> iniciar(@Valid @RequestBody IniciarPagoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(iniciarPago.iniciar(request.otId(), request.tipo(), request.monto(),
                        request.idempotencyKey(), request.urlRetorno()));
    }

    @GetMapping("/ot/{otId}")
    @PreAuthorize("isAuthenticated()")
    public List<PagoIniciadoResponse> listarPorOt(@PathVariable UUID otId) {
        return pagoRepository.buscarPorOt(otId).stream()
                .map(p -> PagoIniciadoResponse.from(p, null))
                .toList();
    }

    @PostMapping("/webhook")
    @PermitAll
    public ResponseEntity<PagoIniciadoResponse> webhook(
            @Valid @RequestBody WebhookPagoRequest request,
            HttpServletRequest httpRequest) {
        String payloadCrudo;
        try {
            payloadCrudo = objectMapper.writeValueAsString(request);
        } catch (Exception _) {
            payloadCrudo = request.toString();
        }
        String xSignature = httpRequest.getHeader("X-Signature");
        String headersFirma = xSignature != null
                ? "X-Signature=" + xSignature + "; firma=" + request.firma()
                : "firma=" + request.firma();
        Pago actualizado = confirmarWebhook.confirmar(
                request.referenciaExterna(),
                request.estado(),
                request.monto(),
                request.moneda(),
                request.timestamp(),
                request.firma(),
                payloadCrudo,
                headersFirma);
        return ResponseEntity.ok(PagoIniciadoResponse.from(actualizado, null));
    }

    @PostMapping("/webhook/wompi")
    @PermitAll
    public ResponseEntity<PagoIniciadoResponse> webhookWompi(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-Event-Checksum", required = false) String headerChecksum) {
        if (!(pasarela instanceof WompiPasarelaPagoAdapter wompi)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Pasarela Wompi no esta activa");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(rawBody);
        } catch (Exception _) {
            throw new WebhookInvalidoException("Payload de webhook Wompi invalido");
        }
        if (!wompi.verificarChecksumEvento(root, headerChecksum)) {
            throw new WebhookInvalidoException("Checksum de webhook Wompi invalido");
        }
        JsonNode tx = root.path("data").path("transaction");
        String referencia = tx.path("reference").asText("");
        String estado = tx.path("status").asText("");
        long amountInCents = tx.path("amount_in_cents").asLong(-1L);
        String moneda = tx.path("currency").asText("COP");
        long timestamp = root.path("timestamp").asLong(0L);
        if (referencia.isBlank() || estado.isBlank() || amountInCents <= 0) {
            throw new WebhookInvalidoException("Datos incompletos en evento de transaccion Wompi");
        }
        BigDecimal monto = BigDecimal.valueOf(amountInCents, 2);
        String firmaInterna = wompi.firmarInterno(referencia, estado, monto, moneda, timestamp);
        String checksumBody = root.path("signature").path("checksum").asText("");
        String headersFirma = headerChecksum != null
                ? "X-Event-Checksum=" + headerChecksum + "; checksum=" + checksumBody
                : "checksum=" + checksumBody;

        Pago actualizado = confirmarWebhook.confirmar(
                referencia, estado, monto, moneda, timestamp, firmaInterna, rawBody, headersFirma);
        return ResponseEntity.ok(PagoIniciadoResponse.from(actualizado, null));
    }

    @PostMapping("/{id}/simular")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<PagoIniciadoResponse> simular(@PathVariable UUID id,
            @RequestParam(defaultValue = "APPROVED") String estado) {
        if (!(pasarela instanceof SimuladorPasarelaPagoAdapter simulador)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Simulacion disponible solo con pasarela simulada");
        }
        Pago pago = pagoRepository.buscarPorId(PagoId.desde(id))
                .orElseThrow(() -> new PagoNoEncontradoException(PagoId.desde(id)));
        long ts = Instant.now().getEpochSecond();
        String firma = simulador.firmar(pago.getReferenciaExterna(), estado, pago.getMonto(), pago.getMoneda(), ts);
        Pago actualizado = confirmarWebhook.confirmar(
                pago.getReferenciaExterna(), estado, pago.getMonto(), pago.getMoneda(), ts, firma);
        return ResponseEntity.ok(PagoIniciadoResponse.from(actualizado, null));
    }

    public record IniciarPagoRequest(
            @NotNull UUID otId,
            @NotNull TipoPago tipo,
            @NotNull @DecimalMin("1.00") BigDecimal monto,
            @NotBlank String idempotencyKey,
            String urlRetorno) {
    }

    public record WebhookPagoRequest(
            @NotBlank String referenciaExterna,
            @NotBlank String estado,
            @NotNull BigDecimal monto,
            @NotBlank String moneda,
            long timestamp,
            @NotBlank String firma) {
    }
}
