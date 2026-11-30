package com.sena.cold_day.core.modules.administracion.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.exception.LiquidacionNoEncontradaException;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.LiquidacionId;
import com.sena.cold_day.core.shared.domain.ArchivoNoEncontradoException;
import com.sena.cold_day.core.shared.domain.EnlaceArchivo;
import com.sena.cold_day.core.shared.domain.GestorArchivos;

/** Contabilidad abre el archivo del comprobante con un enlace temporal. */
@Service
public class ObtenerArchivoComprobanteUseCase {

    private final LiquidacionRepository liquidacionRepository;
    private final GestorArchivos gestor;

    public ObtenerArchivoComprobanteUseCase(LiquidacionRepository liquidacionRepository, GestorArchivos gestor) {
        this.liquidacionRepository = liquidacionRepository;
        this.gestor = gestor;
    }

    @Transactional(readOnly = true)
    public EnlaceArchivo obtener(LiquidacionId liquidacionId) {
        Liquidacion liquidacion = liquidacionRepository.buscarPorId(liquidacionId)
                .orElseThrow(() -> new LiquidacionNoEncontradaException(liquidacionId));
        if (!liquidacion.tieneArchivo()) {
            throw new ArchivoNoEncontradoException("La liquidacion no tiene archivo de comprobante");
        }
        return gestor.enlace(liquidacion.getArchivo());
    }
}
