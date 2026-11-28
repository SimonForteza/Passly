package com.passly.asistente.internal.negocio;

import com.passly.asistente.AsistenteNoDisponibleException;
import com.passly.asistente.LimiteDelAsistenteException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

/**
 * El Adapter contra un servidor HTTP real y minimo (el del JDK), sin Spring (PAS-57). Asi se
 * prueban de verdad el timeout de 5 s y el mapeo de cada respuesta del gateway.
 */
class GatewayDeIaTest {

    private HttpServer servidor;
    private final AtomicReference<String> cuerpoRecibido = new AtomicReference<>();
    private final AtomicReference<String> usuarioRecibido = new AtomicReference<>();
    private volatile int estado = 200;
    private volatile String respuesta = "{\"descripcion\":\"Jazz bajo las estrellas.\"}";
    private volatile long demoraMs = 0;

    @BeforeEach
    void levantarGatewayFalso() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/v1/descripciones", intercambio -> {
            cuerpoRecibido.set(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            usuarioRecibido.set(intercambio.getRequestHeaders().getFirst("X-Usuario-Id"));
            try {
                Thread.sleep(demoraMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] bytes = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, bytes.length);
            intercambio.getResponseBody().write(bytes);
            intercambio.close();
        });
        servidor.start();
    }

    @AfterEach
    void apagar() {
        servidor.stop(0);
    }

    private GatewayDeIa adapter() {
        return new GatewayDeIa(RestClient.builder(), "http://127.0.0.1:" + servidor.getAddress().getPort());
    }

    private static ModeloDeLenguaje.DatosParaElModelo datos() {
        return new ModeloDeLenguaje.DatosParaElModelo("Jazz", "Parque", "2027-03-20T22:00Z", "trio");
    }

    @Test
    void mandaLosDatosComoJsonConElUsuarioYDevuelveLaDescripcion() {
        assertThat(adapter().redactarDescripcion(datos(), 7L)).isEqualTo("Jazz bajo las estrellas.");
        assertThat(usuarioRecibido.get()).isEqualTo("7");
        assertThat(cuerpoRecibido.get()).contains("\"nombre\":\"Jazz\"", "\"lugar\":\"Parque\"", "\"notas\":\"trio\"");
    }

    @Test
    void sinProveedorConfiguradoElGatewayResponde503YSeTraduceANoDisponible() {
        estado = 503;
        respuesta = "{\"error\":\"sin_proveedor\"}";

        assertThatThrownBy(() -> adapter().redactarDescripcion(datos(), 7L))
                .isInstanceOf(AsistenteNoDisponibleException.class)
                .hasFieldOrPropertyWithValue("motivo", "el gateway respondio 503");
    }

    @Test
    void elLimiteDelGatewaySeTraduceA429() {
        estado = 429;
        respuesta = "{\"error\":\"limite\"}";

        assertThatThrownBy(() -> adapter().redactarDescripcion(datos(), 7L))
                .isInstanceOf(LimiteDelAsistenteException.class);
    }

    @Test
    void unGatewayCaidoSeTraduceANoDisponible() throws IOException {
        int puertoLibre;
        try (ServerSocket s = new ServerSocket(0)) {
            puertoLibre = s.getLocalPort();
        }
        GatewayDeIa sinGateway = new GatewayDeIa(RestClient.builder(), "http://127.0.0.1:" + puertoLibre);

        assertThatThrownBy(() -> sinGateway.redactarDescripcion(datos(), 7L))
                .isInstanceOf(AsistenteNoDisponibleException.class);
    }

    @Test
    void unGatewayLentoCortaALosCincoSegundosSinColgarElHilo() {
        demoraMs = 8_000;
        long inicio = System.nanoTime();

        assertThatThrownBy(() -> adapter().redactarDescripcion(datos(), 7L))
                .isInstanceOf(AsistenteNoDisponibleException.class);

        long transcurrido = Duration.ofNanos(System.nanoTime() - inicio).toMillis();
        assertThat(transcurrido).isCloseTo(5_000L, within(1_500L));
    }

    @Test
    void unaRespuestaSinCuerpoSeTraduceANoDisponible() {
        respuesta = "null";

        assertThatThrownBy(() -> adapter().redactarDescripcion(datos(), 7L))
                .isInstanceOf(AsistenteNoDisponibleException.class);
    }
}
