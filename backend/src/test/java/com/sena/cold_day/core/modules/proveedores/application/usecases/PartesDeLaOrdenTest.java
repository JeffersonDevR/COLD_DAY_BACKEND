package com.sena.cold_day.core.modules.proveedores.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.clientes.domain.repository.ClienteRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.aggregates.Tecnico;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;

class PartesDeLaOrdenTest {

    @Test
    void incluyeAlTecnicoYAlClienteDeLaOrden() {
        TecnicoRepository tecnicos = mock(TecnicoRepository.class);
        ClienteRepository clientes = mock(ClienteRepository.class);
        Tecnico tecnico = mock(Tecnico.class);
        UUID otId = UUID.randomUUID();
        when(tecnico.getUsuarioId()).thenReturn(7L);
        when(tecnicos.findByIdAndActivoTrue(any())).thenReturn(Optional.of(tecnico));
        when(clientes.usuarioIdDelClienteDeOt(otId)).thenReturn(Optional.of(9L));

        assertThat(new PartesDeLaOrden(tecnicos, clientes).usuarios(otId, UUID.randomUUID()))
                .containsExactlyInAnyOrder(7L, 9L);
    }
}
