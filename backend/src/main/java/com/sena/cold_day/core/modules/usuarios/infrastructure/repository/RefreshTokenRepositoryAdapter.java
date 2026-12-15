package com.sena.cold_day.core.modules.usuarios.infrastructure.repository;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.sena.cold_day.core.modules.usuarios.domain.repository.RefreshTokenRepository;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.SesionRefresco;
import com.sena.cold_day.core.modules.usuarios.infrastructure.persistence.RefreshTokenJpaEntity;
import com.sena.cold_day.core.modules.usuarios.infrastructure.persistence.SpringDataRefreshTokenRepository;

@Repository
public class RefreshTokenRepositoryAdapter implements RefreshTokenRepository {

    private final SpringDataRefreshTokenRepository repository;

    public RefreshTokenRepositoryAdapter(SpringDataRefreshTokenRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public SesionRefresco guardar(SesionRefresco sesion) {
        return repository.saveAndFlush(RefreshTokenJpaEntity.fromDomain(sesion)).toDomain();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SesionRefresco> buscarPorHash(String tokenHash) {
        return repository.findByTokenHash(tokenHash).map(RefreshTokenJpaEntity::toDomain);
    }

    @Override
    @Transactional
    public boolean marcarUsado(Long id, Instant ahora) {
        return repository.marcarUsado(id, ahora) == 1;
    }

    @Override
    @Transactional
    public void revocarFamilia(String familia) {
        repository.revocarFamilia(familia);
    }

    @Override
    @Transactional
    public void revocarPorUsuario(Long usuarioId, Instant ahora) {
        repository.revocarPorUsuario(usuarioId, ahora);
    }

    @Override
    @Transactional
    public void eliminarExpirados(Instant ahora) {
        repository.eliminarExpirados(ahora);
    }
}
