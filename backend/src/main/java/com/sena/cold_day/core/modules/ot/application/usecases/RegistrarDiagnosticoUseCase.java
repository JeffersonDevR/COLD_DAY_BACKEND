package com.sena.cold_day.core.modules.ot.application.usecases;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.ot.application.dto.DiagnosticoRequest;
import com.sena.cold_day.core.modules.ot.application.dto.OtResponse;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.exception.OtNoEncontradoException;
import com.sena.cold_day.core.modules.ot.domain.exception.TecnicoNoAsignadoException;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.ActorOt;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.Diagnostico;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.Presupuesto;
import com.sena.cold_day.core.modules.proveedores.application.usecases.SolicitarInsumoUseCase;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.PerfilTecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.Point;

/**
 * RF-F1-11: the assigned technician records the detected fault and the budget
 * (labor + parts), advancing {@code EN_CAMINO -> EN_DIAGNOSTICO} and presenting
 * the budget to the client. A non-assigned technician is a 403 and nothing is
 * persisted.
 *
 * <p>When the diagnosis declares insumo lines, the dispatch is triggered AFTER
 * the diagnosis is persisted (spec disp.R1/R2, design flow (b)): only the
 * assigned technician can reach it (the guard above), and the request is a
 * separate root that never blocks the OT. Zero insumos create no request and
 * leave the diagnóstico flow unchanged.
 */
@Service
public class RegistrarDiagnosticoUseCase {

    private final OtRepository otRepository;
    private final TecnicoRepository tecnicoRepository;
    private final SolicitarInsumoUseCase solicitarInsumo;
    private final Clock clock;

    public RegistrarDiagnosticoUseCase(OtRepository otRepository, TecnicoRepository tecnicoRepository,
            SolicitarInsumoUseCase solicitarInsumo, Clock clock) {
        this.otRepository = otRepository;
        this.tecnicoRepository = tecnicoRepository;
        this.solicitarInsumo = solicitarInsumo;
        this.clock = clock;
    }

    @Transactional
    public OtResponse registrar(UsuarioId usuarioId, OtId otId, DiagnosticoRequest request) {
        Ot ot = otRepository.buscarPorId(otId).orElseThrow(() -> new OtNoEncontradoException(otId));
        Tecnico tecnico = tecnicoRepository.findByUsuarioIdAndActivoTrue(usuarioId.valor())
                .orElseThrow(() -> new PerfilTecnicoNoEncontradoException(usuarioId.valor()));
        if (!tecnico.getId().equals(ot.getTecnicoId())) {
            throw new TecnicoNoAsignadoException(otId, tecnico.getId());
        }

        // Resolved before any write: with lines and no location anywhere nothing is persisted.
        Point destino = DestinoInsumos.resolver(ot, tecnico, request.insumos());

        Instant ahora = clock.instant();
        Diagnostico diagnostico = new Diagnostico(request.fallaDetectada(), request.observaciones(), ahora);
        // Con presupuesto diferido y repuestos pedidos, el precio lo ponen los
        // proveedores: el presupuesto queda pendiente hasta que el tecnico lo complete.
        boolean esperaProveedores = request.presupuestoDiferido()
                && request.insumos() != null && !request.insumos().isEmpty();
        Presupuesto presupuesto = esperaProveedores
                ? Presupuesto.conRepuestosPendientes(request.costoManoObra(), ahora)
                : new Presupuesto(request.costoManoObra(), request.costoRepuestos(), ahora);

        ot.registrarDiagnostico(diagnostico, ActorOt.TECNICO, ahora);
        ot.presupuestar(presupuesto);
        Ot guardada = otRepository.save(ot);

        // spec disp.R1/AD5: the insumo lines live in the despacho tables, not in
        // the diagnóstico JSON column; zero lines create no request and never fail.
        solicitarInsumo.solicitar(guardada.getId().valor(), tecnico.getId().valor(), destino, request.insumos(),
                request.observaciones());
        return OtResponse.fromDomain(guardada);
    }
}
