package com.sena.cold_day.core.modules.administracion.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.sena.cold_day.core.modules.administracion.domain.aggregates.Liquidacion;
import com.sena.cold_day.core.modules.administracion.domain.repository.LiquidacionRepository;
import com.sena.cold_day.core.modules.administracion.domain.valueobjects.MedioPago;
import com.sena.cold_day.core.modules.ot.domain.valueobjects.OtId;
import com.sena.cold_day.core.modules.tecnicos.domain.valueobjects.TecnicoId;
import com.sena.cold_day.support.FkFixtures;

/**
 * Dos escrituras concurrentes sobre la misma liquidacion (p. ej. el archivo y la
 * referencia del comprobante): la segunda no puede pisar a la primera en silencio.
 */
@SpringBootTest
class LiquidacionBloqueoOptimistaIT {

    @Autowired JdbcTemplate jdbc;
    @Autowired LiquidacionRepository liquidaciones;
    @Autowired SpringDataLiquidacionRepository springData;
    @Autowired PlatformTransactionManager tm;

    @Test
    void laSegundaEscrituraConcurrenteFallaConConflictoEnVezDePisarALaPrimera() {
        FkFixtures fx = new FkFixtures(jdbc);
        Liquidacion creada = liquidaciones.save(Liquidacion.registrar(OtId.desde(fx.ot(UUID.randomUUID())),
                TecnicoId.desde(fx.tecnico(UUID.randomUUID())), new BigDecimal("100000.00"), MedioPago.EFECTIVO,
                new BigDecimal("0.10"), Instant.now()));
        UUID id = creada.getId().valor();

        TransactionTemplate a = new TransactionTemplate(tm);
        TransactionTemplate b = new TransactionTemplate(tm);
        b.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> a.executeWithoutResult(txA -> {
            LiquidacionJpaEntity vistaA = springData.findById(id).orElseThrow(); // lee la version actual
            b.executeWithoutResult(txB -> {                                      // otra peticion escribe y confirma
                LiquidacionJpaEntity vistaB = springData.findById(id).orElseThrow();
                Liquidacion deB = vistaB.toDomain();
                deB.adjuntarArchivo(new com.sena.cold_day.core.shared.domain.ArchivoAdjunto(
                        "comprobantes/x/a.jpg", "image/jpeg", java.time.Instant.EPOCH));
                deB.cargarComprobante("REF-B");
                vistaB.applyFromDomain(deB);
            });
            Liquidacion deA = vistaA.toDomain();                                 // A decide con datos ya viejos
            deA.adjuntarArchivo(new com.sena.cold_day.core.shared.domain.ArchivoAdjunto(
                    "comprobantes/x/a.jpg", "image/jpeg", java.time.Instant.EPOCH));
            deA.cargarComprobante("REF-A");
            vistaA.applyFromDomain(deA);
        })).isInstanceOf(ObjectOptimisticLockingFailureException.class);

        assertThat(springData.findById(id).orElseThrow().toDomain().getComprobanteUrl()).isEqualTo("REF-B");
    }
}
