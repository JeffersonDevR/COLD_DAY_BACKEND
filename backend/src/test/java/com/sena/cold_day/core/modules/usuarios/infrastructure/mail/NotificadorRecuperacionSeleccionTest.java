package com.sena.cold_day.core.modules.usuarios.infrastructure.mail;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.sena.cold_day.core.modules.usuarios.domain.services.NotificadorRecuperacion;
import com.sena.cold_day.core.modules.usuarios.infrastructure.config.MailConfig;

/**
 * Exactly one {@link NotificadorRecuperacion} for every combination of
 * {@code app.mail.provider} × {@code app.mail.enabled}: two beans would make the
 * recovery listener ambiguous and abort startup.
 */
class NotificadorRecuperacionSeleccionTest {

    // Logging last: its @ConditionalOnMissingBean must see the other two first.
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(MailConfig.class, SmtpNotificadorRecuperacion.class,
                    ResendNotificadorRecuperacion.class, LoggingNotificadorRecuperacion.class)
            .withPropertyValues(
                    "app.mail.host=smtp.example.co",
                    "app.mail.username=cuenta",
                    "app.mail.password=secreto",
                    "app.mail.from=no-reply@coldday.co",
                    "app.mail.reset-url-base=https://www.coldday.co/recuperar",
                    "app.mail.resend-api-key=re_test");

    @ParameterizedTest
    @CsvSource({
        "resend, true,  ResendNotificadorRecuperacion",
        "resend, false, ResendNotificadorRecuperacion",
        "smtp,   true,  SmtpNotificadorRecuperacion",
        "smtp,   false, LoggingNotificadorRecuperacion",
    })
    void eligeUnSoloNotificador(String provider, boolean enabled, String esperado) {
        runner.withPropertyValues("app.mail.provider=" + provider, "app.mail.enabled=" + enabled)
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(NotificadorRecuperacion.class);
                    assertThat(ctx.getBean(NotificadorRecuperacion.class).getClass().getSimpleName())
                            .isEqualTo(esperado);
                });
    }

    @Test
    void sinProveedorConCorreoActivoUsaSmtp() {
        runner.withPropertyValues("app.mail.enabled=true")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(NotificadorRecuperacion.class);
                    assertThat(ctx).getBean(NotificadorRecuperacion.class)
                            .isInstanceOf(SmtpNotificadorRecuperacion.class);
                });
    }

    @Test
    void sinProveedorNiCorreoActivoSoloRegistra() {
        runner.run(ctx -> {
            assertThat(ctx).hasSingleBean(NotificadorRecuperacion.class);
            assertThat(ctx).getBean(NotificadorRecuperacion.class)
                    .isInstanceOf(LoggingNotificadorRecuperacion.class);
        });
    }
}
