package com.sena.cold_day.core.modules.administracion.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.core.shared.domain.ArchivoAdjunto;
import com.sena.cold_day.support.FkFixtures;

/** {@code aprobada_por} (V26) sobrevive al viaje a la base de datos y se borra al revocar. */
@SpringBootTest
class LiquidacionAprobadaPorIT {

    @Autowired JdbcTemplate jdbc;
    @Autowired LiquidacionRepository liquidaciones;

    @Test
    void aprobadaPorSeGuardaYSeLeeYQuedaMarcadaAlRevocar() {
        FkFixtures fx = new FkFixtures(jdbc);
        Liquidacion liquidacion = Liquidacion.registrar(OtId.desde(fx.ot(UUID.randomUUID())),
                TecnicoId.desde(fx.tecnico(UUID.randomUUID())), new BigDecimal("100000.00"), MedioPago.EFECTIVO,
                new BigDecimal("0.10"), Instant.now());
        liquidacion.adjuntarArchivo(new ArchivoAdjunto("comprobantes/x/a.jpg", "image/jpeg", Instant.EPOCH));
        liquidacion.cargarComprobante("REF-1");
        liquidacion.aprobarAutomaticamente(Instant.now());

        var guardada = liquidaciones.save(liquidacion);

        assertThat(liquidaciones.buscarPorId(guardada.getId()).orElseThrow().getAprobadaPor()).isEqualTo("SISTEMA");

        var releida = liquidaciones.buscarPorId(guardada.getId()).orElseThrow();
        releida.revocar("No corresponde", Instant.now());
        liquidaciones.save(releida);

        assertThat(liquidaciones.buscarPorId(guardada.getId()).orElseThrow().getAprobadaPor()).isEqualTo("REVOCADA");
    }
}
