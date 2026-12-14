package com.sena.cold_day.core.shared.infrastructure.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

class CorsPropertiesTest {

    @Test
    void rechazaWildcardExacto() {
        assertThrows(IllegalStateException.class, () -> new CorsProperties(List.of("*")));
    }

    @Test
    void rechazaWildcardEnSubdominio() {
        assertThrows(IllegalStateException.class,
                () -> new CorsProperties(List.of("https://*.example.com")));
    }

    @Test
    void rechazaPlaceholderSinResolver() {
        assertThrows(IllegalStateException.class,
                () -> new CorsProperties(List.of("${CORS_ALLOWED_ORIGINS}")));
    }

    @Test
    void aceptaOrigenesExplicitos() {
        CorsProperties props = new CorsProperties(List.of("https://coldday.co", "capacitor://localhost"));
        assertEquals(List.of("https://coldday.co", "capacitor://localhost"), props.allowedOrigins());
    }
}
