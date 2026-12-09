package com.sena.cold_day.core.shared.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.Rol;
import com.sena.cold_day.core.modules.usuarios.domain.valueobjects.UsuarioId;
import com.sena.cold_day.core.shared.infrastructure.security.JwtTokenIssuer;

/** El limite de 10 MB se ejerce contra Tomcat real (MockMvc no lo toca): 400 con mensaje, sin cortar la conexion. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ArchivoDemasiadoGrandeIT {

    @LocalServerPort int puerto;
    @Autowired JwtTokenIssuer tokenIssuer;

    @Test
    void unArchivoDeOnceMbRecibe400ConMensajeYNoUnReset() throws Exception {
        String limite = "----limite";
        ByteArrayOutputStream cuerpo = new ByteArrayOutputStream();
        cuerpo.write(("--" + limite + "\r\nContent-Disposition: form-data; name=\"archivo\"; filename=\"x.pdf\"\r\n"
                + "Content-Type: application/pdf\r\n\r\n%PDF-").getBytes());
        cuerpo.write(new byte[11 * 1024 * 1024]);
        cuerpo.write(("\r\n--" + limite + "--\r\n").getBytes());
        String token = tokenIssuer.emitir(new UsuarioId(424242L), Rol.TECNICO, 0).valor();

        HttpResponse<String> respuesta = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + "/api/v1/tecnicos/me/documentos/1/archivo"))
                        .header("Authorization", "Bearer " + token)
                        .header("Content-Type", "multipart/form-data; boundary=" + limite)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(cuerpo.toByteArray())).build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(respuesta.statusCode()).isEqualTo(400);
        assertThat(respuesta.body()).contains("El archivo supera 10 MB");
    }
}
