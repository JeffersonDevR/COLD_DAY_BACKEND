package com.sena.cold_day.core.modules.pqrs.domain.repository;

import java.util.Optional;

import com.sena.cold_day.core.modules.pqrs.domain.aggregates.SolicitudPqrs;

public interface SolicitudPqrsRepository {

    SolicitudPqrs guardar(SolicitudPqrs solicitud);

    Optional<SolicitudPqrs> buscarPorNumeroRadicado(String numeroRadicado);

    long siguienteSecuencia();
}
