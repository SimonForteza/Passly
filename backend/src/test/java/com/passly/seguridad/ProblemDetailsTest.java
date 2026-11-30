package com.passly.seguridad;

import com.passly.usuarios.Rol;
import com.passly.usuarios.UsuarioService;
import com.passly.usuarios.dto.CrearUsuarioRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PAS-52, barrido de Problem Details (RFC 9457): los errores que no son de un modulo (JSON mal
 * formado, ruta inexistente, metodo no permitido, parametro invalido, falta de permiso) tambien
 * salen en ProblemDetail, con el status correcto y sin traza.
 *
 * <p>Contra un servidor real y no MockMvc: varios de estos errores Spring los resuelve con
 * {@code sendError} y el contenedor los reenvia a {@code /error}, cosa que MockMvc no hace.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "passly.facturacion.consumidor-activo=false",
        "passly.mensajeria.publicador-activo=false",
        "passly.mensajeria.consumidores-ticket-activos=false"})
class ProblemDetailsTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int puerto;
    @Autowired
    private UsuarioService usuarioService;

    private String token;

    @BeforeEach
    void iniciarSesionComoComprador() throws Exception {
        String email = "problem-" + UUID.randomUUID() + "@test.passly";
        usuarioService.registrarUsuario(new CrearUsuarioRequest(email, "Comprador", "passly1234", Rol.COMPRADOR));
        var login = enviar("POST", "/api/auth/login",
                "{\"email\":\"" + email + "\",\"password\":\"passly1234\"}", null);
        assertThat(login.statusCode()).isEqualTo(200);
        token = JSON.readTree(login.body()).get("token").asString();
    }

    @Test
    void jsonMalFormadoDa400() throws Exception {
        esProblema(enviar("POST", "/api/ventas/carrito/items", "{\"idTipoEntrada\": ", token), 400);
    }

    @Test
    void rutaInexistenteDa404() throws Exception {
        esProblema(enviar("GET", "/api/no-existe", null, token), 404);
    }

    @Test
    void metodoNoPermitidoDa405() throws Exception {
        esProblema(enviar("DELETE", "/api/eventos", null, token), 405);
    }

    @Test
    void parametroDeTipoInvalidoDa400YNo500() throws Exception {
        esProblema(enviar("GET", "/api/eventos/no-es-un-numero", null, token), 400);
    }

    @Test
    void unCompradorEnUnaOperacionDeOrganizadorRecibe403() throws Exception {
        esProblema(enviar("POST", "/api/eventos/1/publicacion", null, token), 403);
    }

    @Test
    void sinTokenDa401() throws Exception {
        esProblema(enviar("GET", "/api/ventas/carrito", null, null), 401);
    }

    /** DEF-010: la regla publica de /api/productoras/{id} no puede abrir tambien /mias. */
    @Test
    void misProductorasSinTokenDa401() throws Exception {
        esProblema(enviar("GET", "/api/productoras/mias", null, null), 401);
    }

    /** DEF-015 (Schemathesis): multipart sin boundary es un pedido mal formado, no un 500. */
    @Test
    void multipartSinBoundaryDa400() throws Exception {
        var pedido = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + "/api/ventas/carrito"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data")
                .GET().build();
        esProblema(http.send(pedido, HttpResponse.BodyHandlers.ofString()), 400);
    }

    /** DEF-015 (Schemathesis): un parametro sin nombre en la URL es un 400, no un 500. */
    @Test
    void queryStringMalFormadoDa400() throws Exception {
        esProblema(enviar("GET", "/api/eventos?=-1.1&productora=1", null, token), 400);
    }

    /** DEF-016 (Schemathesis): una segunda productora con el mismo CUIT da 409, no 500. */
    @Test
    void productoraConCuitRepetidoDa409() throws Exception {
        String cuit = String.valueOf(20_000_000_000L + (long) (Math.random() * 9_999_999_999L));
        String alta = "{\"nombreComercial\":\"%s\",\"cuit\":\"" + cuit + "\"}";
        assertThat(enviar("POST", "/api/productoras", alta.formatted("Cuit A " + UUID.randomUUID()), token)
                .statusCode()).isEqualTo(201);
        esProblema(enviar("POST", "/api/productoras", alta.formatted("Cuit B " + UUID.randomUUID()), token), 409);
    }

    private HttpResponse<String> enviar(String metodo, String ruta, String cuerpo, String bearer) throws Exception {
        var pedido = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Accept", "application/json")
                .method(metodo, cuerpo == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(cuerpo));
        if (cuerpo != null) {
            pedido.header("Content-Type", "application/json");
        }
        if (bearer != null) {
            pedido.header("Authorization", "Bearer " + bearer);
        }
        return http.send(pedido.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void esProblema(HttpResponse<String> respuesta, int status) {
        assertThat(respuesta.statusCode()).isEqualTo(status);
        assertThat(respuesta.headers().firstValue("Content-Type")).hasValueSatisfying(
                tipo -> assertThat(tipo).startsWith("application/problem+json"));
        JsonNode problema = JSON.readTree(respuesta.body());
        assertThat(problema.get("status").asInt()).isEqualTo(status);
        assertThat(problema.has("detail")).isTrue();
        assertThat(problema.has("trace")).isFalse();
        assertThat(respuesta.body()).doesNotContain("Exception", "at com.passly");
    }
}
