package com.sena.cold_day.core.modules.administracion.infrastructure.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registra los porcentajes de comision configurables. */
@Configuration
@EnableConfigurationProperties(ComisionesProperties.class)
public class ComisionesConfig {
}
