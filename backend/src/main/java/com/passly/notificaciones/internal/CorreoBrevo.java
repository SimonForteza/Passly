package com.passly.notificaciones.internal;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "passly.correo.brevo.activo", havingValue = "true")
class CorreoBrevo {
    private static final Logger LOG = LoggerFactory.getLogger(CorreoBrevo.class);
    private final RestClient cliente;
    private final JsonMapper json;
    private final String remitente;
    private final String destinatario;
    private final long despuesDeId;
    private final boolean todos;

    @Autowired
    CorreoBrevo(RestClient.Builder builder, JsonMapper json,
                @Value("${passly.correo.brevo.api-key}") String clave,
                @Value("${passly.correo.brevo.remitente}") String remitente,
                @Value("${passly.correo.brevo.destinatario-piloto}") String destinatario,
                @Value("${passly.correo.brevo.despues-de-id}") long despuesDeId,
                @Value("${passly.correo.brevo.todos:false}") boolean todos) {
        this(crearCliente(builder, clave), json, remitente, destinatario, despuesDeId, todos);
    }

    CorreoBrevo(RestClient cliente, JsonMapper json, String remitente, String destinatario, long despuesDeId) {
        this(cliente, json, remitente, destinatario, despuesDeId, false);
    }

    CorreoBrevo(RestClient cliente, JsonMapper json, String remitente, String destinatario,
                long despuesDeId, boolean todos) {
        this.cliente = cliente;
        this.json = json;
        this.remitente = direccion(remitente);
        this.destinatario = todos && (destinatario == null || destinatario.isBlank())
                ? null : direccion(destinatario);
        if (despuesDeId < 0) {
            throw new IllegalArgumentException("Falta el límite inicial de la cola del piloto Brevo");
        }
        this.despuesDeId = despuesDeId;
        this.todos = todos;
    }

    boolean admite(Correo correo) {
        if (correo.id == null || correo.id <= despuesDeId) {
            return false;
        }
        if (!todos) {
            return destinatario.equalsIgnoreCase(correo.destinatario);
        }
        return destinatarioSeguro(correo.destinatario);
    }

    void enviar(Correo correo) {
        String destino = todos ? direccion(correo.destinatario) : destinatario;
        var adjuntos = correo.adjuntos.entrySet().stream()
                .map(adjunto -> new Adjunto(adjunto.getKey(), adjunto.getValue().contenidoBase64()))
                .toList();
        String idempotencia = UUID.nameUUIDFromBytes(("passly-brevo:" + remitente + ":" + destino + ":" + correo.id)
                .getBytes(StandardCharsets.UTF_8)).toString();
        var solicitud = new Mensaje(new Remitente(remitente, "Passly Dev Team"), List.of(new Destino(destino)),
                correo.asunto, correo.cuerpo, adjuntos, Map.of("IdempotencyKey", idempotencia));
        try {
            var respuesta = cliente.post().uri("/v3/smtp/email").contentType(MediaType.APPLICATION_JSON)
                    .body(solicitud).retrieve().toBodilessEntity();
            if (!respuesta.getStatusCode().is2xxSuccessful()) {
                throw new RestClientException("Brevo no aceptó el correo");
            }
        } catch (RestClientResponseException e) {
            if (!esReintentoYaAceptado(e)) {
                LOG.warn("Brevo no aceptó el correo {} (HTTP {})", correo.id, e.getStatusCode().value());
                throw e;
            }
        }
    }

    private boolean esReintentoYaAceptado(RestClientResponseException e) {
        if (!e.getStatusCode().is4xxClientError()) {
            return false;
        }
        try {
            var error = json.readTree(e.getResponseBodyAsByteArray());
            return "duplicate_parameter".equals(error.path("code").asString())
                    && error.path("message").asString().toLowerCase(Locale.ROOT).contains("idempotency");
        } catch (tools.jackson.core.JacksonException invalido) {
            return false;
        }
    }

    private static RestClient crearCliente(RestClient.Builder builder, String clave) {
        if (clave.isBlank()) {
            throw new IllegalArgumentException("Falta la API key de Brevo");
        }
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var tiempos = new JdkClientHttpRequestFactory(http);
        tiempos.setReadTimeout(Duration.ofSeconds(5));
        return builder.baseUrl("https://api.brevo.com").requestFactory(tiempos)
                .defaultHeader("api-key", clave).build();
    }

    private static String direccion(String valor) {
        try {
            var direccion = new InternetAddress(valor, true);
            direccion.validate();
            if (valor.equals(direccion.getAddress()) && direccion.getPersonal() == null && !direccion.isGroup()) {
                return valor;
            }
        } catch (AddressException ignorada) {
            // No exponer direcciones configuradas en mensajes de arranque.
        }
        throw new IllegalArgumentException("El piloto Brevo requiere un remitente y un destinatario individuales válidos");
    }

    private static boolean destinatarioSeguro(String valor) {
        try {
            String direccion = direccion(valor);
            String host = direccion.substring(direccion.lastIndexOf('@') + 1)
                    .toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
            return !esDominioReservado(host);
        } catch (IllegalArgumentException invalido) {
            return false;
        }
    }

    private static boolean esDominioReservado(String host) {
        return host.equals("localhost") || host.endsWith(".localhost")
                || host.equals("example.com") || host.endsWith(".example.com")
                || host.equals("example.net") || host.endsWith(".example.net")
                || host.equals("example.org") || host.endsWith(".example.org")
                || host.endsWith(".test") || host.endsWith(".example") || host.endsWith(".invalid");
    }

    private record Remitente(String email, String name) {}
    private record Destino(String email) {}
    private record Adjunto(String name, String content) {}
    private record Mensaje(Remitente sender, List<Destino> to, String subject, String textContent,
                           @JsonInclude(JsonInclude.Include.NON_EMPTY) List<Adjunto> attachment,
                           Map<String, String> headers) {}
}
