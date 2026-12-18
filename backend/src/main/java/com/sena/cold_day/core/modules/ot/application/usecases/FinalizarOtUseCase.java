package com.sena.cold_day.core.modules.ot.application.usecases;

import java.math.BigDecimal;
import org.springframework.beans.factory.annotation.Value;
import com.sena.cold_day.core.modules.administracion.application.usecases.RegistrarRepartoCobroUseCase;
import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.events.LiquidacionRegistrada;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.pagos.domain.aggregates.Pago;
import com.sena.cold_day.core.modules.pagos.domain.repository.PagoRepository;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.EstadoPago;
import com.sena.cold_day.core.modules.pagos.domain.valueobjects.TipoPago;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.EstadoValidacion;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.ot.application.dto.OtResponse;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.events.OtFinalizada;
import com.sena.cold_day.core.modules.ot.domain.exception.OtNoEncontradoException;
import com.sena.cold_day.core.modules.ot.domain.exception.TecnicoNoAsignadoException;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.ActorOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.PerfilTecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

/**
 * RF-F1-10: the assigned technician finishes the repair
 * ({@code EN_REPARACION -> FINALIZADA}), the technician is released back to
 * {@code DISPONIBLE} and {@link OtFinalizada} is published so real-time
 * tracking deactivates while the final coordinates remain for audit.
 *
 * <p>Al cerrar tambien se liquida el cobro (presupuesto mas visita): el tecnico
 * queda bloqueado hasta que se apruebe su consignacion (RF-F1-23). Se hace aqui,
 * en la misma transaccion, para que no dependa de un paso aparte del telefono.
 * Lo que el cliente pago en linea ya lo tiene la plataforma: no genera deuda.
 */
@Service
public class FinalizarOtUseCase {

    private final OtRepository otRepository;
    private final TecnicoRepository tecnicoRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final EstimarTarifaUseCase estimarTarifa;
    private final LiquidacionRepository liquidacionRepository;
    private final BigDecimal porcentajeComision;
    private final RegistrarRepartoCobroUseCase reparto;
    private final PagoRepository pagoRepository;

    @SuppressWarnings("java:S107") // Cierre de la orden: tarifa, liquidacion y reparto en la misma transaccion.
    public FinalizarOtUseCase(OtRepository otRepository, TecnicoRepository tecnicoRepository,
            ApplicationEventPublisher events, Clock clock, EstimarTarifaUseCase estimarTarifa,
            LiquidacionRepository liquidacionRepository,
            @Value("${app.liquidacion.comision-porcentaje:0.15}") BigDecimal porcentajeComision,
            RegistrarRepartoCobroUseCase reparto, PagoRepository pagoRepository) {
        this.pagoRepository = pagoRepository;
        this.reparto = reparto;
        this.otRepository = otRepository;
        this.tecnicoRepository = tecnicoRepository;
        this.events = events;
        this.clock = clock;
        this.estimarTarifa = estimarTarifa;
        this.liquidacionRepository = liquidacionRepository;
        this.porcentajeComision = porcentajeComision;
    }

    /** Clientes que aun no envian el medio de pago: se registra como efectivo. */
    @Transactional
    public OtResponse finalizar(UsuarioId usuarioId, OtId otId) {
        return finalizar(usuarioId, otId, null);
    }

    @Transactional
    public OtResponse finalizar(UsuarioId usuarioId, OtId otId, MedioPago medioPago) {
        Ot ot = otRepository.buscarPorId(otId).orElseThrow(() -> new OtNoEncontradoException(otId));
        Tecnico tecnico = tecnicoRepository.findByUsuarioIdAndActivoTrue(usuarioId.valor())
                .orElseThrow(() -> new PerfilTecnicoNoEncontradoException(usuarioId.valor()));
        if (!tecnico.getId().equals(ot.getTecnicoId())) {
            throw new TecnicoNoAsignadoException(otId, tecnico.getId());
        }

        Instant ahora = clock.instant();
        ot.finalizar(ActorOt.TECNICO, ahora);
        registrarTarifaAutoritativa(ot, ahora);
        Ot saved = otRepository.save(ot);
        boolean liquidada = liquidar(saved, tecnico, medioPago == null ? MedioPago.EFECTIVO : medioPago, ahora);
        // Un tecnico suspendido a mitad de la orden no admite el bloqueo: se libera
        // como antes y la deuda sigue impidiendo que vuelva a estar disponible.
        boolean debe = liquidada || liquidacionRepository.existeBloqueadoraPara(tecnico.getId());
        if (debe && tecnico.getEstadoValidacion() == EstadoValidacion.APROBADO) {
            tecnico.bloquearPorLiquidacion();
        } else {
            tecnico.liberarOrden();
        }
        tecnicoRepository.save(tecnico);
        events.publishEvent(new OtFinalizada(otId, saved.getTecnicoId()));
        return OtResponse.fromDomain(saved);
    }

    /** Devuelve {@code true} si el tecnico queda debiendo comision. */
    private boolean liquidar(Ot ot, Tecnico tecnico, MedioPago medioPago, Instant ahora) {
        if (ot.getPresupuesto() == null || liquidacionRepository.buscarPorOt(ot.getId()).isPresent()) {
            return false;
        }
        BigDecimal visita = ot.getTarifaVisita() == null ? BigDecimal.ZERO : ot.getTarifaVisita();
        BigDecimal manoDeObraYVisita = ot.getPresupuesto().costoManoObra().add(visita);
        BigDecimal total = manoDeObraYVisita.add(ot.getPresupuesto().costoRepuestos());
        if (total.signum() <= 0) {
            return false;
        }
        // El reparto separa lo de cada parte y la comision de repuestos de la del tecnico.
        BigDecimal comision = reparto.registrar(ot.getId().valor(), tecnico.getId().valor(), manoDeObraYVisita,
                ot.getPresupuesto().costoRepuestos(), ahora);
        List<Pago> pagos = pagoRepository.buscarPorOt(ot.getId().valor());
        if (aprobado(pagos, TipoPago.SALDO)) {
            // Queda en el historial (y en el recaudo) pero ya saldada: no bloquea.
            Liquidacion saldada = Liquidacion.registrarConComision(ot.getId(), tecnico.getId(), total,
                    MedioPago.TRANSFERENCIA, porcentajeComision, comision, ahora);
            saldada.saldarPorPasarela(ahora);
            registrar(saldada);
            return false;
        }
        if (aprobado(pagos, TipoPago.VISITA)) {
            total = total.subtract(visita);
            comision = comision.subtract(reparto.comisionDeVisita(visita)).max(BigDecimal.ZERO);
            if (total.signum() <= 0) {
                return false;
            }
        }
        registrar(Liquidacion.registrarConComision(ot.getId(), tecnico.getId(), total, medioPago,
                porcentajeComision, comision, ahora));
        return true;
    }

    private void registrar(Liquidacion liquidacion) {
        Liquidacion guardada = liquidacionRepository.save(liquidacion);
        events.publishEvent(new LiquidacionRegistrada(guardada.getId()));
    }

    private static boolean aprobado(List<Pago> pagos, TipoPago tipo) {
        return pagos.stream().anyMatch(pago -> pago.getTipo() == tipo && pago.getEstado() == EstadoPago.APROBADO);
    }

    /**
     * Persists the authoritative visit tariff for the OT's destination. A
     * location-less OT (legacy row) has no destination to price, so no tariff,
     * distance or source is persisted — an explicit, observable no-op rather
     * than a silent skip (tar.R6).
     */
    private void registrarTarifaAutoritativa(Ot ot, Instant ahora) {
        if (ot.getUbicacion() == null) {
            return;
        }
        estimarTarifa.estimarPara(ot.getUbicacion()).ifPresent(tarifa -> ot.registrarTarifaVisita(
                tarifa.tarifa(), tarifa.distanciaKm(), tarifa.tarifaFuente(), ahora));
    }
}
