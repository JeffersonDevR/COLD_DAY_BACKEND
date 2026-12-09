package com.sena.cold_day.core.modules.tecnicos.domain.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.modules.usuarios.infrastructure.persistence.SpringDataUsuarioRepository;

@SpringBootTest
@AutoConfigureMockMvc
class TecnicosEventIT {

    private static final List<TecnicoId> OBSERVED = new CopyOnWriteArrayList<>();

    @TestConfiguration
    static class EventRecordingConfiguration {
        @EventListener
        void onTecnicoCreado(TecnicoCreado event) { OBSERVED.add(event.tecnicoId()); }
    }

    @Autowired MockMvc mockMvc;
    @Autowired TecnicoRepository repository;
    @Autowired SpringDataUsuarioRepository usuarioRepository;
    @Autowired ObjectMapper objectMapper;

    @BeforeEach
    @AfterEach
    void reset() {
        OBSERVED.clear();
        repository.deleteAll();
        usuarioRepository.deleteAll();
    }

    @Test
    void publishesTecnicoCreadoExactlyOnce() throws Exception {
        String body = mockMvc.perform(post("/api/v1/tecnicos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana\",\"correo\":\"ana@example.com\",\"password\":\"secreto123\","
                                + "\"numeroIdentificacion\":\"123\",\"categoriasServicio\":[\"REFRIGERACION\"],"
                                + "\"aceptaHabeasData\":true}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        JsonNode response = objectMapper.readTree(body);
        TecnicoId esperado = TecnicoId.desde(response.get("id").asText());
        assertThat(OBSERVED).hasSize(1);
        assertThat(OBSERVED.getFirst()).isEqualTo(esperado);
    }
}
