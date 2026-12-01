package com.sena.cold_day.core.modules.clientes.infrastructure.persistence;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SpringDataClienteRepository extends JpaRepository<ClienteJpaEntity, UUID> {

    Optional<ClienteJpaEntity> findByUsuarioId(Long usuarioId);

    List<ClienteJpaEntity> findByActivoTrue();

    /** Solo el id de usuario: no hace falta cargar la orden ni el cliente. */
    @Query(value = "select c.usuario_id from clientes c join ot o on o.cliente_id = c.id where o.id = :otId",
            nativeQuery = true)
    Optional<Long> usuarioIdDelClienteDeOt(@Param("otId") UUID otId);

    List<ClienteJpaEntity> findByIdIn(Collection<UUID> ids);
}
