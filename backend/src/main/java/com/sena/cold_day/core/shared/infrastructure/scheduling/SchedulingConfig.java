package com.sena.cold_day.core.shared.infrastructure.scheduling;

import javax.sql.DataSource;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;

/**
 * Enables scheduled tasks (e.g. the daily documentary-vigencia sweep). Kept in
 * shared config so each module owns its jobs but the annotation lives once.
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT5M")
public class SchedulingConfig {

    /**
     * Los jobs de negocio llevan {@code @SchedulerLock}: con N replicas solo una los
     * ejecuta a la vez (tabla {@code shedlock}, reloj de la BD). Los jobs de
     * mantenimiento del SSE en memoria NO se bloquean: son por instancia.
     */
    @Bean
    LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()
                .build());
    }
}
