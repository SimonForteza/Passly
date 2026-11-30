package com.passly.seguridad;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * El contrato OpenAPI se publica sin credenciales y describe la API real. Es el documento contra el
 * que Schemathesis valida las respuestas en el CI (job {@code api}); si deja de publicarse, ese job
 * no tiene contra que comparar.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "passly.facturacion.consumidor-activo=false",
        "passly.mensajeria.publicador-activo=false",
        "passly.mensajeria.consumidores-ticket-activos=false"})
class ContratoOpenApiTest {

    @LocalServerPort
    private int puerto;

    @Test
    void elContratoEsPublicoYDescribeLosEndpointsDeLaApi() throws Exception {
        HttpResponse<String> respuesta = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + "/v3/api-docs")).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        assertThat(respuesta.statusCode()).isEqualTo(200);
        JsonNode contrato = JsonMapper.builder().build().readTree(respuesta.body());
        assertThat(contrato.get("openapi").asString()).startsWith("3.");
        JsonNode rutas = contrato.get("paths");
        assertThat(rutas.has("/api/eventos")).isTrue();
        assertThat(rutas.has("/api/auth/login")).isTrue();
        assertThat(rutas.has("/api/ventas/ordenes")).isTrue();
        assertThat(rutas.has("/api/accesos/validaciones")).isTrue();
        // El mock de la pasarela simula a un tercero: no es parte del contrato de Passly.
        rutas.propertyNames().forEach(ruta -> assertThat(ruta).startsWith("/api/"));
    }
}
