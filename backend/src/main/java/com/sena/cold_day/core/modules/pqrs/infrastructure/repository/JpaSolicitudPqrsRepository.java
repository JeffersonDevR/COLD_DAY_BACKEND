package com.sena.cold_day.core.modules.pqrs.infrastructure.repository;

import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.sena.cold_day.core.modules.pqrs.domain.aggregates.SolicitudPqrs;
import com.sena.cold_day.core.modules.pqrs.domain.repository.SolicitudPqrsRepository;
import com.sena.cold_day.core.modules.pqrs.infrastructure.persistence.SolicitudPqrsJpaEntity;

@Repository
public class JpaSolicitudPqrsRepository implements SolicitudPqrsRepository {

    private final SpringDataSolicitudPqrsRepository springData;

    public JpaSolicitudPqrsRepository(SpringDataSolicitudPqrsRepository springData) {
        this.springData = springData;
    }

    @Override
    public SolicitudPqrs guardar(SolicitudPqrs solicitud) {
        return springData.save(SolicitudPqrsJpaEntity.fromDomain(solicitud)).toDomain();
    }

    @Override
    public Optional<SolicitudPqrs> buscarPorNumeroRadicado(String numeroRadicado) {
        return springData.findByNumeroRadicado(numeroRadicado).map(SolicitudPqrsJpaEntity::toDomain);
    }

    @Override
    public long siguienteSecuencia() {
        return springData.siguienteSecuencia();
    }
}
