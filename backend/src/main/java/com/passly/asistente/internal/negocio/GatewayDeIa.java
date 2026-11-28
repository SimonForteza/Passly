package com.passly.asistente.internal.negocio;

import com.passly.asistente.AsistenteNoDisponibleException;
import com.passly.asistente.LimiteDelAsistenteException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Adapter del Port {@link ModeloDeLenguaje} sobre el gateway de IA ({@code ia-gateway/}, PAS-57).
 *
 * <p><b>Timeout de 5 s, con fallback.</b> Conexion en 2 s y lectura en 5 s: si el gateway (o el
 * proveedor detras) no contesta, el hilo se libera y la persona recibe el mensaje amable en vez
 * de una pantalla colgada. El gateway corta al proveedor a los 4,5 s, antes que este timeout, asi
 * que en la practica la respuesta "no disponible" llega del gateway.
 *
 * <p>Arma su propio {@link RestClient} a partir del builder, en vez de declarar un segundo
 * {@code @Bean RestClient}: Pagos inyecta el suyo por tipo, y un segundo bean lo volveria ambiguo.
 */
@Component
class GatewayDeIa implements ModeloDeLenguaje {

    private final RestClient gateway;

    GatewayDeIa(RestClient.Builder builder, @Value("${passly.asistente.gateway-url}") String urlDelGateway) {
        SimpleClientHttpRequestFactory tiempos = new SimpleClientHttpRequestFactory();
        tiempos.setConnectTimeout(2_000);
        tiempos.setReadTimeout(5_000);
        this.gateway = builder.clone()
                .baseUrl(urlDelGateway)
                .requestFactory(tiempos)
                .build();
    }

    @Override
    public String redactarDescripcion(DatosParaElModelo datos, Long idUsuario) {
        try {
            RespuestaDelGateway respuesta = gateway.post()
                    .uri("/v1/descripciones")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Usuario-Id", String.valueOf(idUsuario))
                    .body(datos)
                    .retrieve()
                    .body(RespuestaDelGateway.class);
            if (respuesta == null) {
                throw new AsistenteNoDisponibleException("el gateway respondio sin cuerpo");
            }
            return respuesta.descripcion();
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS)) {
                throw new LimiteDelAsistenteException();
            }
            throw new AsistenteNoDisponibleException("el gateway respondio " + e.getStatusCode().value(), e);
        } catch (RestClientException e) {
            // Conexion rechazada (gateway caido) o timeout de lectura.
            throw new AsistenteNoDisponibleException("el gateway no respondio: " + e.getClass().getSimpleName(), e);
        }
    }

    record RespuestaDelGateway(String descripcion) {
    }
}
