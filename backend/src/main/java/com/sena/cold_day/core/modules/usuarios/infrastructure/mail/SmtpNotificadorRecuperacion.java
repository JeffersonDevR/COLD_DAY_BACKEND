package com.sena.cold_day.core.modules.usuarios.infrastructure.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import com.sena.cold_day.core.modules.usuarios.domain.events.CuentaInternaInvitada;
import com.sena.cold_day.core.modules.usuarios.domain.events.RecuperacionSolicitada;
import com.sena.cold_day.core.modules.usuarios.domain.services.NotificadorRecuperacion;
import com.sena.cold_day.core.modules.usuarios.infrastructure.config.MailProperties;

/**
 * SMTP delivery of password-recovery tokens (WS8/R1). Active only when
 * {@code app.mail.enabled=true} and {@code app.mail.provider} is {@code smtp} (or unset); otherwise {@link LoggingNotificadorRecuperacion}
 * takes over. TLS is enforced by {@code MailConfig} (M10).
 *
 * <p>The delivery runs from an {@code AFTER_COMMIT} listener, so a transport
 * failure is swallowed (and logged) instead of surfacing to the caller whose
 * request already succeeded: the persisted token hash remains the source of
 * truth and the user can request a new link.
 */
@Component
@ConditionalOnProperty(name = "app.mail.enabled", havingValue = "true")
// Resend tiene prioridad: con MAIL_PROVIDER=resend nunca nacen dos notificadores.
@ConditionalOnProperty(name = "app.mail.provider", havingValue = "smtp", matchIfMissing = true)
public class SmtpNotificadorRecuperacion implements NotificadorRecuperacion {

    private static final Logger log = LoggerFactory.getLogger(SmtpNotificadorRecuperacion.class);

    private final JavaMailSender sender;
    private final MailProperties propiedades;

    public SmtpNotificadorRecuperacion(JavaMailSender sender, MailProperties propiedades) {
        this.sender = sender;
        this.propiedades = propiedades;
    }

    @Override
    public void notificar(RecuperacionSolicitada evento) {
        enviar(evento.usuarioId(), evento.correo(), "Restablece tu contrasena - COLD DAY", cuerpo(evento));
    }

    @Override
    public void invitar(CuentaInternaInvitada evento) {
        enviar(evento.usuarioId(), evento.correo(), CorreoDeInvitacion.ASUNTO,
                CorreoDeInvitacion.cuerpo(propiedades.enlaceDeRecuperacion(evento.token())));
    }

    private void enviar(Long usuarioId, String correo, String asunto, String texto) {
        try {
            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setFrom(propiedades.from());
            mensaje.setTo(correo);
            mensaje.setSubject(asunto);
            mensaje.setText(texto);
            sender.send(mensaje);
        } catch (MailException ex) {
            log.error("No se pudo entregar el correo de cuenta: usuarioId={}", usuarioId, ex);
        }
    }

    private String cuerpo(RecuperacionSolicitada evento) {
        return """
                Hola,

                Recibimos una solicitud para restablecer tu contrasena de COLD DAY.
                Abre este enlace (vigente por 30 minutos):

                %s

                Si no solicitaste el cambio, ignora este mensaje.
                """.formatted(propiedades.enlaceDeRecuperacion(evento.token()));
    }
}
