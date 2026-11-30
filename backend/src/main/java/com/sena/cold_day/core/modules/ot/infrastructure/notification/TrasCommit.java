package com.sena.cold_day.core.modules.ot.infrastructure.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Aplaza un push hasta que la transaccion en curso se confirme: quien lo recibe
 * ya puede leer la oferta y un rollback no deja un aviso huerfano. Sin
 * transaccion lo ejecuta de una vez.
 *
 * <p>No usar desde un listener {@code AFTER_COMMIT}: ahi la sincronizacion sigue
 * activa pero las nuevas ya no se ejecutan, y el aviso se perderia.
 */
public final class TrasCommit {

    private static final Logger log = LoggerFactory.getLogger(TrasCommit.class);

    private TrasCommit() {
    }

    public static void ejecutar(Runnable envio) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            envio.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    envio.run();
                } catch (RuntimeException e) {
                    // Ya se confirmo: un fallo del push no puede romper la respuesta.
                    log.warn("Fallo el envio push tras el commit: {}", e.getClass().getSimpleName());
                }
            }
        });
    }
}
