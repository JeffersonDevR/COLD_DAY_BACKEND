package com.sena.cold_day.core.modules.usuarios.infrastructure.persistence;

import java.time.Instant;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.SesionRefresco;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "refresh_token")
@Getter
@Setter
@NoArgsConstructor
public class RefreshTokenJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(nullable = false, length = 36)
    private String familia;

    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "expira_en", nullable = false)
    private Instant expiraEn;

    @Column(name = "usado_en")
    private Instant usadoEn;

    @Column(nullable = false)
    private boolean revocado;

    public static RefreshTokenJpaEntity fromDomain(SesionRefresco s) {
        RefreshTokenJpaEntity e = new RefreshTokenJpaEntity();
        e.id = s.id();
        e.usuarioId = s.usuarioId().valor();
        e.tokenHash = s.tokenHash();
        e.familia = s.familia();
        e.tokenVersion = s.tokenVersion();
        e.creadoEn = s.creadoEn();
        e.expiraEn = s.expiraEn();
        e.usadoEn = s.usadoEn();
        e.revocado = s.revocado();
        return e;
    }

    public SesionRefresco toDomain() {
        return new SesionRefresco(id, new UsuarioId(usuarioId), tokenHash, familia, tokenVersion, creadoEn,
                expiraEn, usadoEn, revocado);
    }
}
