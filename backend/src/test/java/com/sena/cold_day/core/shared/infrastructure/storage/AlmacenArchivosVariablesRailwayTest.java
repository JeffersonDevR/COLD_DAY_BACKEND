package com.sena.cold_day.core.shared.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import com.sena.cold_day.core.shared.infrastructure.config.ClockConfig;

/**
 * Railway conecta el bucket con nombres estandar AWS_*: el backend los acepta sin mapear, y las
 * variables STORAGE_* (si existen) tienen prioridad. Carga application.properties real.
 */
class AlmacenArchivosVariablesRailwayTest {

    @Nested
    @SpringJUnitConfig(classes = { AlmacenArchivosConfig.class, ClockConfig.class },
            initializers = ConfigDataApplicationContextInitializer.class)
    @TestPropertySource(properties = {
            "AWS_ENDPOINT_URL=https://aws.example.test", "AWS_DEFAULT_REGION=us-east-1",
            "AWS_S3_BUCKET_NAME=bucket-aws", "AWS_ACCESS_KEY_ID=aws-key", "AWS_SECRET_ACCESS_KEY=aws-secret" })
    class SoloVariablesAws {
        @Autowired AlmacenArchivosProperties p;

        @Test
        void seLeenLasVariablesQueInyectaRailway() {
            assertThat(p.endpoint()).isEqualTo("https://aws.example.test");
            assertThat(p.region()).isEqualTo("us-east-1");
            assertThat(p.bucket()).isEqualTo("bucket-aws");
            assertThat(p.accessKey()).isEqualTo("aws-key");
            assertThat(p.secretKey()).isEqualTo("aws-secret");
            assertThat(p.configurado()).isTrue();
        }
    }

    @Nested
    @SpringJUnitConfig(classes = { AlmacenArchivosConfig.class, ClockConfig.class },
            initializers = ConfigDataApplicationContextInitializer.class)
    @TestPropertySource(properties = {
            "STORAGE_ENDPOINT=https://storage.example.test", "STORAGE_BUCKET=bucket-storage",
            "STORAGE_ACCESS_KEY=storage-key", "STORAGE_SECRET_KEY=storage-secret", "STORAGE_REGION=auto",
            "AWS_ENDPOINT_URL=https://aws.example.test", "AWS_S3_BUCKET_NAME=bucket-aws",
            "AWS_ACCESS_KEY_ID=aws-key", "AWS_SECRET_ACCESS_KEY=aws-secret" })
    class StorageTienePrioridad {
        @Autowired AlmacenArchivosProperties p;

        @Test
        void storageGanaSobreAws() {
            assertThat(p.endpoint()).isEqualTo("https://storage.example.test");
            assertThat(p.bucket()).isEqualTo("bucket-storage");
            assertThat(p.accessKey()).isEqualTo("storage-key");
            assertThat(p.secretKey()).isEqualTo("storage-secret");
        }
    }

    @Nested
    @SpringJUnitConfig(classes = { AlmacenArchivosConfig.class, ClockConfig.class },
            initializers = ConfigDataApplicationContextInitializer.class)
    class SinNingunaVariable {
        @Autowired AlmacenArchivosProperties p;

        @Test
        void quedaNoConfiguradoYRegionAuto() {
            assertThat(p.configurado()).isFalse();
            assertThat(p.region()).isEqualTo("auto");
        }
    }
}
