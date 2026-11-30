package com.sena.cold_day.core.shared.infrastructure.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Variables del bucket (STORAGE_*). Vacias = almacenamiento no configurado. */
@ConfigurationProperties("app.storage")
public record AlmacenArchivosProperties(String endpoint, String region, String bucket,
        String accessKey, String secretKey) {

    public boolean configurado() {
        return tiene(bucket) && tiene(endpoint) && tiene(accessKey) && tiene(secretKey);
    }

    private static boolean tiene(String valor) {
        return valor != null && !valor.isBlank();
    }
}
