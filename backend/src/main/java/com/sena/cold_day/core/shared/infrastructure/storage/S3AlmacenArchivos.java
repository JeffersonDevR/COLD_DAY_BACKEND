package com.sena.cold_day.core.shared.infrastructure.storage;

import java.net.URI;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.sena.cold_day.core.shared.domain.AlmacenArchivos;
import com.sena.cold_day.core.shared.domain.AlmacenFallidoException;
import com.sena.cold_day.core.shared.domain.ArchivoNoEncontradoException;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/** Adaptador S3 (bucket privado de Railway: el bucket va como subdominio, no en la ruta). */
class S3AlmacenArchivos implements AlmacenArchivos {

    private static final Logger log = LoggerFactory.getLogger(S3AlmacenArchivos.class);

    private final String bucket;
    private final S3Client cliente;
    private final S3Presigner firmador;

    S3AlmacenArchivos(AlmacenArchivosProperties p) {
        this.bucket = p.bucket();
        Region region = Region.of(p.region() == null || p.region().isBlank() ? "auto" : p.region());
        var credenciales = StaticCredentialsProvider.create(AwsBasicCredentials.create(p.accessKey(), p.secretKey()));
        var servicio = S3Configuration.builder().pathStyleAccessEnabled(false).build();
        URI endpoint = URI.create(p.endpoint());
        // WHEN_REQUIRED: los S3 compatibles no siempre aceptan los checksums por defecto del SDK nuevo.
        this.cliente = S3Client.builder().endpointOverride(endpoint).region(region)
                .credentialsProvider(credenciales).serviceConfiguration(servicio)
                .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
                .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED).build();
        this.firmador = S3Presigner.builder().endpointOverride(endpoint).region(region)
                .credentialsProvider(credenciales).serviceConfiguration(servicio).build();
    }

    @Override
    public void guardar(String clave, byte[] contenido, String tipoContenido) {
        try {
            cliente.putObject(PutObjectRequest.builder().bucket(bucket).key(clave)
                    .contentType(tipoContenido).build(), RequestBody.fromBytes(contenido));
        } catch (SdkException e) {
            log.error("Fallo al guardar un archivo en el bucket", e);
            throw new AlmacenFallidoException(e);
        }
    }

    /** Tope defensivo: el mismo de la subida (10 MB). */
    private static final int MAXIMO_BYTES = 10 * 1024 * 1024;

    @Override
    public byte[] leer(String clave) {
        try (var entrada = cliente.getObject(GetObjectRequest.builder().bucket(bucket).key(clave).build())) {
            byte[] contenido = entrada.readNBytes(MAXIMO_BYTES + 1);
            if (contenido.length > MAXIMO_BYTES) {
                throw new AlmacenFallidoException(new IllegalStateException("El archivo supera el limite de lectura"));
            }
            return contenido;
        } catch (NoSuchKeyException e) {
            throw new ArchivoNoEncontradoException("No encontramos el archivo");
        } catch (SdkException | java.io.IOException e) {
            log.error("Fallo al leer un archivo del bucket", e);
            throw new AlmacenFallidoException(e);
        }
    }

    @Override
    public URI enlaceTemporal(String clave, String tipoContenido, Duration vigencia) {
        try {
            var peticion = GetObjectPresignRequest.builder().signatureDuration(vigencia)
                    .getObjectRequest(GetObjectRequest.builder().bucket(bucket).key(clave)
                            .responseContentType(tipoContenido).responseContentDisposition("inline").build()).build();
            return firmador.presignGetObject(peticion).url().toURI();
        } catch (SdkException | java.net.URISyntaxException e) {
            log.error("Fallo al firmar un enlace del bucket", e);
            throw new AlmacenFallidoException(e);
        }
    }
}
