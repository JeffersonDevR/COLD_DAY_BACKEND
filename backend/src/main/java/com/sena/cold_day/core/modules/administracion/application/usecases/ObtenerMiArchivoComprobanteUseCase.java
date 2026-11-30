package com.sena.cold_day.core.modules.administracion.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.exception.LiquidacionNoEncontradaException;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.modules.ot.domain.exception.TecnicoNoAsignadoException;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.PerfilTecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.domain.ArchivoNoEncontradoException;
import com.sena.cold_day.core.shared.domain.EnlaceArchivo;
import com.sena.cold_day.core.shared.domain.GestorArchivos;

/** El tecnico asignado abre el comprobante de su propia consignacion (enlace temporal de 5 minutos). */
@Service
public class ObtenerMiArchivoComprobanteUseCase {

    private final LiquidacionRepository liquidacionRepository;
    private final TecnicoRepository tecnicoRepository;
    private final GestorArchivos gestor;

    public ObtenerMiArchivoComprobanteUseCase(LiquidacionRepository liquidacionRepository,
            TecnicoRepository tecnicoRepository, GestorArchivos gestor) {
        this.liquidacionRepository = liquidacionRepository;
        this.tecnicoRepository = tecnicoRepository;
        this.gestor = gestor;
    }

    @Transactional(readOnly = true)
    public EnlaceArchivo obtener(UsuarioId usuarioId, LiquidacionId liquidacionId) {
        Liquidacion liquidacion = liquidacionRepository.buscarPorId(liquidacionId)
                .orElseThrow(() -> new LiquidacionNoEncontradaException(liquidacionId));
        Tecnico tecnico = tecnicoRepository.findByUsuarioIdAndActivoTrue(usuarioId.valor())
                .orElseThrow(() -> new PerfilTecnicoNoEncontradoException(usuarioId.valor()));
        if (!tecnico.getId().equals(liquidacion.getTecnicoId())) {
            throw new TecnicoNoAsignadoException(liquidacion.getOtId(), tecnico.getId());
        }
        if (!liquidacion.tieneArchivo()) {
            throw new ArchivoNoEncontradoException("La liquidacion no tiene archivo de comprobante");
        }
        return gestor.enlace(liquidacion.getArchivo());
    }
}
