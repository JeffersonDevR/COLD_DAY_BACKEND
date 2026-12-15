package com.sena.cold_day.core.modules.geolocalizacion.infrastructure.listeners;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.sena.cold_day.core.modules.geolocalizacion.application.usecases.DesactivarTrackingTecnicoUseCase;
import com.sena.cold_day.core.modules.tecnicos.domain.exception.TecnicoNoEncontradoException;
import com.sena.cold_day.core.modules.tecnicos.domain.repository.TecnicoRepository;
import com.sena.cold_day.core.modules.usuarios.domain.events.CuentaUsuarioAnonimizada;

@Component
public class AnonimizacionTrackingListener {

    private static final Logger log = LoggerFactory.getLogger(AnonimizacionTrackingListener.class);

    private final TecnicoRepository tecnicoRepository;
    private final DesactivarTrackingTecnicoUseCase desactivarTracking;

    public AnonimizacionTrackingListener(TecnicoRepository tecnicoRepository,
            DesactivarTrackingTecnicoUseCase desactivarTracking) {
        this.tecnicoRepository = tecnicoRepository;
        this.desactivarTracking = desactivarTracking;
    }

    @EventListener
    public void onCuentaAnonimizada(CuentaUsuarioAnonimizada evento) {
        tecnicoRepository.findByUsuarioIdAndActivoTrue(evento.usuarioId().valor())
                .ifPresent(tecnico -> {
                    try {
                        desactivarTracking.desactivar(tecnico.getId());
                    } catch (TecnicoNoEncontradoException ex) {
                        log.debug("Tecnico ya desactivado al anonimizar usuario {}", evento.usuarioId().valor());
                    }
                });
    }
}
