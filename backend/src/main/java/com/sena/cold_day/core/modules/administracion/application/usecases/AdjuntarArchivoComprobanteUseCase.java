package com.sena.cold_day.core.modules.administracion.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.administracion.application.dto.LiquidacionResponse;
import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.exception.LiquidacionNoEncontradaException;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.ot.domain.aggregates.Ot;
import com.sena.cold_day.core.modules.ot.domain.exception.TecnicoNoAsignadoException;
import com.sena.cold_day.core.modules.ot.domain.repository.OtRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.PerfilTecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.ArchivoValidado;
import com.sena.cold_day.core.shared.domain.GestorArchivos;

/** El tecnico asignado adjunta la foto o PDF de la consignacion antes de enviar la referencia. */
@Service
public class AdjuntarArchivoComprobanteUseCase {

    private final LiquidacionRepository liquidacionRepository;
    private final TecnicoRepository tecnicoRepository;
    private final OtRepository otRepository;
    private final GestorArchivos gestor;

    public AdjuntarArchivoComprobanteUseCase(LiquidacionRepository liquidacionRepository,
            TecnicoRepository tecnicoRepository, OtRepository otRepository, GestorArchivos gestor) {
        this.liquidacionRepository = liquidacionRepository;
        this.tecnicoRepository = tecnicoRepository;
        this.otRepository = otRepository;
        this.gestor = gestor;
    }

    @Transactional
    public LiquidacionResponse adjuntar(UsuarioId usuarioId, LiquidacionId liquidacionId, ArchivoValidado archivo) {
        Liquidacion liquidacion = liquidacionRepository.buscarPorId(liquidacionId)
                .orElseThrow(() -> new LiquidacionNoEncontradaException(liquidacionId));
        Tecnico tecnico = tecnicoRepository.findByUsuarioIdAndActivoTrue(usuarioId.valor())
                .orElseThrow(() -> new PerfilTecnicoNoEncontradoException(usuarioId.valor()));
        if (!tecnico.getId().equals(liquidacion.getTecnicoId())) {
            throw new TecnicoNoAsignadoException(liquidacion.getOtId(), tecnico.getId());
        }
        liquidacion.exigirAdmiteArchivo();
        liquidacion.adjuntarArchivo(gestor.guardar("comprobantes/" + liquidacionId.valor(), archivo));
        Liquidacion guardada = liquidacionRepository.save(liquidacion);
        return LiquidacionResponse.fromDomain(guardada)
                .conOtCodigo(otRepository.buscarPorId(guardada.getOtId()).map(Ot::getCodigo).orElse(null));
    }
}
