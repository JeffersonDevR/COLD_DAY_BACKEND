package com.sena.cold_day.core.shared.errors;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import com.sena.cold_day.core.shared.domain.AlmacenFallidoException;
import com.sena.cold_day.core.shared.domain.ArchivoInvalidoException;
import com.sena.cold_day.core.shared.domain.ArchivoNoEncontradoException;
import com.sena.cold_day.core.shared.domain.ArchivoNoReemplazableException;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/** Los rechazos del usuario (400/404/409) no son fallos de infraestructura: no van a ERROR ni con traza. */
class GlobalControllerAdviceLogTest {

    private final GlobalControllerAdvice advice = new GlobalControllerAdvice();
    private final Logger logger = (Logger) LoggerFactory.getLogger(GlobalControllerAdvice.class);
    private final ListAppender<ILoggingEvent> eventos = new ListAppender<>();

    @BeforeEach
    void escuchar() {
        eventos.start();
        logger.addAppender(eventos);
    }

    @AfterEach
    void soltar() {
        logger.detachAppender(eventos);
    }

    @Test
    void losRechazosDeArchivoNoSeRegistranComoError() {
        advice.handleArchivoInvalido(new ArchivoInvalidoException("El archivo esta vacio"));
        advice.handleArchivoNoEncontrado(new ArchivoNoEncontradoException("Documento no encontrado"));
        advice.handleArchivoNoReemplazable(new ArchivoNoReemplazableException("No se puede reemplazar"));

        assertThat(eventos.list).noneMatch(e -> e.getLevel().isGreaterOrEqual(Level.ERROR));
        assertThat(eventos.list).noneMatch(e -> e.getThrowableProxy() != null);
    }

    @Test
    void elFalloDelBucketSiSeRegistraComoErrorConTraza() {
        advice.handleAlmacenFallido(new AlmacenFallidoException(new RuntimeException("detalle-sdk")));

        assertThat(eventos.list).anyMatch(e -> e.getLevel() == Level.ERROR && e.getThrowableProxy() != null);
    }
}
