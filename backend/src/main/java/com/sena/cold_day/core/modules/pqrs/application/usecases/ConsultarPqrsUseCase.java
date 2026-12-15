package com.sena.cold_day.core.modules.pqrs.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.pqrs.domain.aggregates.SolicitudPqrs;
import com.sena.cold_day.core.modules.pqrs.domain.exception.SolicitudPqrsNoEncontradaException;
import com.sena.cold_day.core.modules.pqrs.domain.repository.SolicitudPqrsRepository;

@Service
public class ConsultarPqrsUseCase {

    private final SolicitudPqrsRepository repository;

    public ConsultarPqrsUseCase(SolicitudPqrsRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public SolicitudPqrs consultar(String numeroRadicado) {
        return repository.buscarPorNumeroRadicado(numeroRadicado)
                .orElseThrow(() -> new SolicitudPqrsNoEncontradaException(numeroRadicado));
    }
}
