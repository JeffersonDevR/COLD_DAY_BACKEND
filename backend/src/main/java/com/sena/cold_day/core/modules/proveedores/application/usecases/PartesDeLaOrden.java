package com.sena.cold_day.core.modules.proveedores.application.usecases;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.sena.cold_day.core.modules.clientes.domain.repository.ClienteRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;

/**
 * Usuarios que ya participan en una orden: el tecnico que pide los repuestos y el
 * cliente de la orden. Ninguno puede ademas ser su proveedor, aunque tenga ese
 * perfil: una persona actua con un solo rol en la misma orden.
 */
@Component
public class PartesDeLaOrden {

    private final TecnicoRepository tecnicoRepository;
    private final ClienteRepository clienteRepository;

    public PartesDeLaOrden(TecnicoRepository tecnicoRepository, ClienteRepository clienteRepository) {
        this.tecnicoRepository = tecnicoRepository;
        this.clienteRepository = clienteRepository;
    }

    public Set<Long> usuarios(UUID otId, UUID tecnicoId) {
        Set<Long> usuarios = new HashSet<>();
        tecnicoRepository.findByIdAndActivoTrue(TecnicoId.desde(tecnicoId))
                .ifPresent(tecnico -> usuarios.add(tecnico.getUsuarioId()));
        clienteRepository.usuarioIdDelClienteDeOt(otId).ifPresent(usuarios::add);
        return usuarios;
    }
}
