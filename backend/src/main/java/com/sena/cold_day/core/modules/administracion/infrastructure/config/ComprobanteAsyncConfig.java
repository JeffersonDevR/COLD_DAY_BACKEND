package com.sena.cold_day.core.modules.administracion.infrastructure.config;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** Hilos propios para trabajo posterior al comprobante, para no ocupar los de las peticiones HTTP. */
@Configuration
@EnableAsync
public class ComprobanteAsyncConfig {

    @Bean("comprobanteExecutor")
    public Executor comprobanteExecutor() {
        ThreadPoolTaskExecutor ejecutor = new ThreadPoolTaskExecutor();
        ejecutor.setCorePoolSize(2);
        ejecutor.setMaxPoolSize(4);
        ejecutor.setQueueCapacity(20);
        ejecutor.setThreadNamePrefix("comprobante-");
        // Cola llena: se descarta sin bloquear al llamador; la liquidación queda para revisión manual.
        ejecutor.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());
        return ejecutor;
    }
}
