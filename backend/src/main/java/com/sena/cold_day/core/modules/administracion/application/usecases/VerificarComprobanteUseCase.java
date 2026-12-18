package com.sena.cold_day.core.modules.administracion.application.usecases;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.administracion.application.dto.LiquidacionResponse;
import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.events.LiquidacionAprobada;
import com.sena.cold_day.core.modules.administracion.domain.events.LiquidacionRechazada;
import com.sena.cold_day.core.modules.administracion.domain.exception.LiquidacionNoEncontradaException;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.EstadoLiquidacion;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.CodigoOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.TecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.usuarios.domain.aggregates.Usuario;
import com.sena.cold_day.core.modules.usuarios.domain.repository.UsuarioRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

/**
 * CU-13 / RF-F1-24: el administrador audita el comprobante de consignacion y lo
 * aprueba o rechaza. La aprobacion reactiva la habilitacion operativa del
 * tecnico de forma inmediata; el rechazo lo mantiene bloqueado.
 */
@Service
public class VerificarComprobanteUseCase {

    private final LiquidacionRepository liquidacionRepository;
    private final TecnicoRepository tecnicoRepository;
    private final UsuarioRepository usuarioRepository;
    private final OtRepository otRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public VerificarComprobanteUseCase(LiquidacionRepository liquidacionRepository,
            TecnicoRepository tecnicoRepository, UsuarioRepository usuarioRepository,
            OtRepository otRepository, ApplicationEventPublisher events, Clock clock) {
        this.liquidacionRepository = liquidacionRepository;
        this.tecnicoRepository = tecnicoRepository;
        this.usuarioRepository = usuarioRepository;
        this.otRepository = otRepository;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public LiquidacionResponse aprobar(LiquidacionId liquidacionId) {
        return aprobarYLiberar(liquidacionId, liquidacion -> liquidacion.aprobar(clock.instant()));
    }

    /** Aprobación del sistema (temporal, sin pasarela): mismo desbloqueo, marcada como SISTEMA. */
    @Transactional
    public LiquidacionResponse aprobarAutomaticamente(LiquidacionId liquidacionId) {
        return aprobarYLiberar(liquidacionId, liquidacion -> liquidacion.aprobarAutomaticamente(clock.instant()));
    }

    /** El cliente pago el saldo en linea tras el cierre: mismo desbloqueo, marcada como PASARELA. */
    @Transactional
    public LiquidacionResponse saldarPorPasarela(LiquidacionId liquidacionId) {
        return aprobarYLiberar(liquidacionId, liquidacion -> liquidacion.saldarPorPasarela(clock.instant()));
    }

    private LiquidacionResponse aprobarYLiberar(LiquidacionId liquidacionId, Consumer<Liquidacion> aprobacion) {
        Liquidacion liquidacion = liquidacionRepository.buscarPorId(liquidacionId)
                .orElseThrow(() -> new LiquidacionNoEncontradaException(liquidacionId));
        aprobacion.accept(liquidacion);
        Liquidacion guardada = liquidacionRepository.save(liquidacion);
        Tecnico tecnico = tecnicoRepository.findByIdAndActivoTrue(guardada.getTecnicoId())
                .orElseThrow(() -> new TecnicoNoEncontradoException(guardada.getTecnicoId()));
        if (tecnico.estaBloqueadoPorLiquidacion()
                && !liquidacionRepository.existeBloqueadoraPara(tecnico.getId())) {
            tecnico.desbloquearTrasConsignacion();
            tecnicoRepository.save(tecnico);
        }
        events.publishEvent(new LiquidacionAprobada(guardada.getId()));
        return LiquidacionResponse.fromDomain(guardada).conOtCodigo(codigoDe(guardada.getOtId()));
    }

    @Transactional
    public LiquidacionResponse rechazar(LiquidacionId liquidacionId, String motivo) {
        Liquidacion liquidacion = liquidacionRepository.buscarPorId(liquidacionId)
                .orElseThrow(() -> new LiquidacionNoEncontradaException(liquidacionId));
        liquidacion.rechazar(motivo, clock.instant());
        Liquidacion guardada = liquidacionRepository.save(liquidacion);
        events.publishEvent(new LiquidacionRechazada(guardada.getId(), motivo));
        return LiquidacionResponse.fromDomain(guardada).conOtCodigo(codigoDe(guardada.getOtId()));
    }

    @Transactional(readOnly = true)
    public List<LiquidacionResponse> listarPendientes() {
        return enriquecer(liquidacionRepository.buscarPorEstado(EstadoLiquidacion.EN_VERIFICACION));
    }

    @Transactional(readOnly = true)
    public List<LiquidacionResponse> listarTodas() {
        return listarTodas(0, 100);
    }

    @Transactional(readOnly = true)
    public List<LiquidacionResponse> listarTodas(int page, int size) {
        return enriquecer(liquidacionRepository.listarPaginadas(page, size));
    }

    private List<LiquidacionResponse> enriquecer(List<Liquidacion> liquidaciones) {
        if (liquidaciones.isEmpty()) {
            return List.of();
        }
        // Una sola lectura de OT para todo el lote (antes: una por liquidacion).
        Map<OtId, Ot> ots = otRepository
                .buscarPorIds(liquidaciones.stream().map(Liquidacion::getOtId).toList())
                .stream()
                .collect(Collectors.toMap(Ot::getId, ot -> ot, (primera, segunda) -> primera));
        Map<UUID, String> nombres = new HashMap<>();
        return liquidaciones.stream()
                .map(liquidacion -> LiquidacionResponse.fromDomain(liquidacion).conTecnicoNombre(
                        liquidacion.getTecnicoId() == null ? null
                                : nombres.computeIfAbsent(liquidacion.getTecnicoId().valor(),
                                        this::nombreTecnico))
                        .conOtCodigo(codigoDe(ots, liquidacion.getOtId())))
                .toList();
    }

    /** Codigo legible de la OT; null si no existe. Ya resuelto en lote. */
    private CodigoOt codigoDe(Map<OtId, Ot> ots, OtId otId) {
        Ot ot = ots.get(otId);
        return ot == null ? null : ot.getCodigo();
    }

    /** Igual que arriba pero para una sola liquidacion (aprobar/rechazar). */
    private CodigoOt codigoDe(OtId otId) {
        return otRepository.buscarPorId(otId).map(Ot::getCodigo).orElse(null);
    }

    private String nombreTecnico(UUID tecnicoId) {
        return tecnicoRepository.findByIdAndActivoTrue(TecnicoId.desde(tecnicoId))
                .flatMap(tecnico -> usuarioRepository.buscarPorId(new UsuarioId(tecnico.getUsuarioId())))
                .map(Usuario::getNombre)
                .orElse(null);
    }
}
