package com.sena.cold_day.core.modules.usuarios.infrastructure.persistence;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpringDataRefreshTokenRepository extends JpaRepository<RefreshTokenJpaEntity, Long> {

    Optional<RefreshTokenJpaEntity> findByTokenHash(String tokenHash);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RefreshTokenJpaEntity t set t.usadoEn = :ahora where t.id = :id and t.usadoEn is null "
            + "and t.revocado = false")
    int marcarUsado(@Param("id") Long id, @Param("ahora") Instant ahora);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RefreshTokenJpaEntity t set t.revocado = true where t.familia = :familia")
    int revocarFamilia(@Param("familia") String familia);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update RefreshTokenJpaEntity t set t.revocado = true, t.usadoEn = COALESCE(t.usadoEn, :ahora) where t.usuarioId = :usuarioId and t.revocado = false")
    int revocarPorUsuario(@Param("usuarioId") Long usuarioId, @Param("ahora") Instant ahora);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from RefreshTokenJpaEntity t where t.expiraEn < :ahora")
    int eliminarExpirados(@Param("ahora") Instant ahora);
}
