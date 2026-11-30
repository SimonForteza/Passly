package com.passly.pagos.internal.proveedores;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.passly.pagos.dto.DatosDeTarjetaDTO;
import com.passly.pagos.dto.SolicitudDeCobroDTO;
import com.passly.pagos.internal.ProveedorDePago;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Adapter de {@link ProveedorDePago} contra la API de <b>Mercado Pago</b>, pensado para su
 * <b>sandbox</b> con tarjetas de prueba (PAS-62). Se activa con
 * {@code passly.pagos.proveedor=mercadopago} ({@code PASSLY_PAGOS_PROVEEDOR}); sin eso, el
 * proveedor es el mock.
 *
 * <p><b>Cobro</b>, en tres llamadas:
 * <ol>
 *   <li>{@code GET /v1/payment_methods/search?bins=...}: el medio de pago de la tarjeta
 *       ({@code visa}, {@code master}, {@code debvisa}...).</li>
 *   <li>{@code POST /v1/card_tokens?public_key=...}: tokeniza la tarjeta. Es la llamada que hace
 *       MercadoPago.js en el navegador.</li>
 *   <li>{@code POST /v1/payments} con el token, {@code binary_mode: true} (aprobado o rechazado
 *       en el acto, sin "pendiente") y {@code X-Idempotency-Key} = la referencia del cobro, que es
 *       la Idempotency-Key de la compra (PAS-52). Si el reintento de
 *       {@code ResilienciaDePasarela} repite el pedido, Mercado Pago no cobra dos veces.</li>
 * </ol>
 * <b>Reversion:</b> {@code POST /v1/payments/{id}/refunds}, devolucion total.
 *
 * <p><b>Errores</b>, segun el contrato de {@link ProveedorDePago}:
 * <ul>
 *   <li>{@code status: rejected}: el resultado es un cobro no aprobado, y se responde 402.</li>
 *   <li>Un 400 (datos de tarjeta que Mercado Pago no acepta) tambien es rechazo: es un problema
 *       de la tarjeta, no del proveedor. El log guarda el mensaje y los codigos de Mercado Pago
 *       (nunca los datos de la tarjeta), porque un 400 tambien puede ser de configuracion:
 *       "Invalid users involved" (2034) era el pagador por defecto (DEF-021).</li>
 *   <li>Un BIN sin medio de pago se rechaza sin tokenizar la tarjeta.</li>
 *   <li>El resto (5xx, 401 por credenciales, timeout, sin red) sale como excepcion y
 *       {@code ResilienciaDePasarela} lo convierte en 503.</li>
 * </ul>
 *
 * <p><b>Credenciales:</b> {@code PASSLY_MERCADOPAGO_ACCESS_TOKEN} y
 * {@code PASSLY_MERCADOPAGO_PUBLIC_KEY}, solo en {@code .env} o en el panel del deploy. Sin
 * ellas el backend no arranca con este proveedor. El access token va en un header
 * {@code Authorization} y nunca se loguea. La public key es publica por diseño de Mercado Pago.
 *
 * <p><b>Pagador:</b> {@code passly.pagos.mercadopago.email-del-pagador}. Tiene que ser un email
 * comun: Mercado Pago rechaza con "Invalid users involved" un {@code @testuser.com} que no sea una
 * cuenta de prueba de la misma aplicacion (DEF-021).
 *
 * <p><b>Limite conocido:</b> en produccion la tarjeta se tokenizaria en el navegador (Card Form
 * de MercadoPago.js) y el numero no pasaria por el backend. Aca se tokeniza del lado del servidor
 * porque el contrato de compra de Passly ya recibe la tarjeta (la misma forma que usa el mock);
 * para el sandbox alcanza y no hay que cambiar el front.
 */
@Component
// Rama de la demo: se elige con passly.pagos.proveedor-de-la-demo, fija en mock (application.yml).
@ConditionalOnProperty(name = "passly.pagos.proveedor-de-la-demo", havingValue = "mercadopago")
class ProveedorMercadoPago implements ProveedorDePago {

    private static final Logger log = LoggerFactory.getLogger(ProveedorMercadoPago.class);
    private static final String APROBADO = "approved";
    private static final String TIPO_DE_DOCUMENTO = "DNI";
    private static final Pattern IDENTIFICADOR_DE_TRAZA = Pattern.compile("[A-Za-z0-9._:-]{1,128}");
    /** Pagador por defecto del sandbox (DEF-021): un email comun, no uno de {@code @testuser.com}. */
    static final String EMAIL_DEL_PAGADOR = "passly-comprador-prueba@example.com";

    private final RestClient api;
    private final String publicKey;
    private final String emailDelPagador;
    private final String documentoDelTitular;

    @Autowired
    ProveedorMercadoPago(
            RestClient.Builder builder,
            @Value("${passly.pagos.mercadopago.base-url:https://api.mercadopago.com}") String baseUrl,
            @Value("${passly.pagos.mercadopago.access-token:}") String accessToken,
            @Value("${passly.pagos.mercadopago.public-key:}") String publicKey,
            @Value("${passly.pagos.mercadopago.email-del-pagador:" + EMAIL_DEL_PAGADOR + "}") String emailDelPagador,
            @Value("${passly.pagos.mercadopago.documento-del-titular:12345678}") String documentoDelTitular,
            @Value("${passly.pagos.resiliencia.timeout:5s}") Duration timeout
    ) {
        this(cliente(conTimeouts(builder, timeout), baseUrl, accessToken, publicKey), publicKey, emailDelPagador,
                documentoDelTitular);
    }

    /** Los tests lo usan con un cliente atado a {@code MockRestServiceServer}. */
    ProveedorMercadoPago(RestClient api, String publicKey, String emailDelPagador, String documentoDelTitular) {
        this.api = api;
        this.publicKey = publicKey;
        this.emailDelPagador = emailDelPagador;
        this.documentoDelTitular = documentoDelTitular;
    }

    /**
     * Arma el cliente con el access token en el header {@code Authorization}. Sin credenciales, el
     * backend no arranca: es mejor que descubrirlo en la primera compra.
     */
    static RestClient cliente(RestClient.Builder builder, String baseUrl, String accessToken, String publicKey) {
        if (accessToken == null || accessToken.isBlank() || publicKey == null || publicKey.isBlank()) {
            throw new IllegalStateException("Con PASSLY_PAGOS_PROVEEDOR=mercadopago hay que definir "
                    + "PASSLY_MERCADOPAGO_ACCESS_TOKEN y PASSLY_MERCADOPAGO_PUBLIC_KEY (las credenciales de prueba "
                    + "del panel de Mercado Pago).");
        }
        // Nunca las credenciales: solo si son de prueba.
        log.info("Pasarela de pago: Mercado Pago ({})",
                accessToken.startsWith("TEST-") ? "credenciales de prueba" : "credenciales que no empiezan con TEST-");
        return builder
                .baseUrl(baseUrl)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .build();
    }

    /**
     * El limite de lectura de cada llamada es el mismo que el de la resiliencia
     * ({@code PASSLY_PASARELA_TIMEOUT}, 5 s por defecto), como en el cliente SOAP de AFIP. Si fuera
     * fijo, subir ese timeout no alcanzaria: el sandbox de Mercado Pago tarda a veces mas de 5 s en
     * aprobar un pago (medido el 30/11: de 1,5 s a 17,5 s), ver docs/mercado-pago.md.
     */
    private static RestClient.Builder conTimeouts(RestClient.Builder builder, Duration timeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(2_000);
        requestFactory.setReadTimeout(timeout);
        return builder.requestFactory(requestFactory);
    }

    @Override
    public Cobro cobrar(SolicitudDeCobroDTO solicitud) {
        DatosDeTarjetaDTO tarjeta = solicitud.tarjeta();
        String referencia = solicitud.referencia();
        PagoMp pago;
        try {
            String marca = medioDePago(tarjeta.numero(), referencia);
            if (marca == null) {
                log.info("Cobro {} rechazado: Mercado Pago no tiene un medio de pago para ese BIN",
                        solicitud.referencia());
                return rechazado("mp-medio-no-soportado");
            }
            String token = tokenizar(tarjeta, referencia);
            pago = conTraza("crear_pago", referencia, () -> api.post()
                    .uri("/v1/payments")
                    .header("X-Idempotency-Key", solicitud.referencia())
                    .body(new PedidoDePago(
                            solicitud.monto(),
                            token,
                            "Entradas Passly",
                            1,
                            marca,
                            new Pagador(emailDelPagador, documento()),
                            solicitud.referencia(),
                            true))
                    .retrieve()
                    .toEntity(PagoMp.class));
        } catch (HttpClientErrorException.BadRequest datosInvalidos) {
            log.warn("Cobro {} rechazado: Mercado Pago respondio 400 ({})", solicitud.referencia(),
                    motivo(datosInvalidos));
            return rechazado("mp-datos-invalidos");
        }

        boolean aprobado = APROBADO.equals(pago.status());
        if (!aprobado) {
            log.info("Cobro {} rechazado por Mercado Pago: {} ({})",
                    solicitud.referencia(), pago.status(), pago.detalle());
        }
        return new Cobro(String.valueOf(pago.id()), aprobado, fecha(pago.fechaDeAprobacion(), pago.fechaDeCreacion()));
    }

    @Override
    public Reversion revertir(String idTransaccion, String referencia) {
        ReembolsoMp reembolso = api.post()
                .uri("/v1/payments/{id}/refunds", idTransaccion)
                .header("X-Idempotency-Key", "reversion-" + referencia)
                .body(Map.of())
                .retrieve()
                .body(ReembolsoMp.class);
        return new Reversion(String.valueOf(reembolso.id()), fecha(reembolso.fechaDeCreacion(), null));
    }

    @Override
    public String nombre() {
        return "mercadopago";
    }

    private String tokenizar(DatosDeTarjetaDTO tarjeta, String referencia) {
        // Validado por DatosDeTarjetaDTO: MM/AA.
        int mes = Integer.parseInt(tarjeta.vencimiento().substring(0, 2));
        int anio = 2000 + Integer.parseInt(tarjeta.vencimiento().substring(3, 5));
        TokenMp token = conTraza("tokenizar", referencia, () -> api.post()
                .uri(uri -> uri.path("/v1/card_tokens").queryParam("public_key", publicKey).build())
                .body(new PedidoDeToken(tarjeta.numero(), mes, anio, tarjeta.codigoSeguridad(),
                        new Titular(tarjeta.titular(), documento())))
                .retrieve()
                .toEntity(TokenMp.class));
        return token.id();
    }

    /**
     * El {@code payment_method_id} ("visa", "master", "debvisa"...) para el BIN de la tarjeta, como
     * hace {@code mp.getPaymentMethods} de MercadoPago.js. No se adivina por el prefijo: la
     * Mastercard de prueba empieza con 50, y el BIN no alcanza para separar credito de debito.
     *
     * @return {@code null} si Mercado Pago no tiene un medio de pago para ese BIN
     */
    private String medioDePago(String numero, String referencia) {
        MediosDePagoMp medios = conTraza("buscar_medio", referencia, () -> api.get()
                .uri(uri -> uri.path("/v1/payment_methods/search")
                        .queryParam("public_key", publicKey)
                        .queryParam("bins", numero.substring(0, 6))
                        .build())
                .retrieve()
                .toEntity(MediosDePagoMp.class));
        if (medios == null || medios.results() == null || medios.results().isEmpty()) {
            return null;
        }
        return medios.results().getFirst().id();
    }

    private static <T> T conTraza(String etapa, String referencia, Supplier<ResponseEntity<T>> llamar) {
        long inicio = System.nanoTime();
        try {
            ResponseEntity<T> respuesta = llamar.get();
            registrarTraza(etapa, referencia, respuesta.getStatusCode().value(), respuesta.getHeaders(), inicio);
            return respuesta.getBody();
        } catch (RestClientResponseException error) {
            registrarTraza(etapa, referencia, error.getStatusCode().value(), error.getResponseHeaders(), inicio);
            throw error;
        } catch (ResourceAccessException error) {
            registrarTraza(etapa, referencia, "sin_respuesta", null, inicio);
            throw error;
        }
    }

    private static void registrarTraza(String etapa, String referencia, Object estado, HttpHeaders headers, long inicio) {
        String requestId = headers == null ? null : headers.getFirst("X-Request-Id");
        log.info("Traza Mercado Pago: etapa={} referencia={} http={} duracion_ms={} request_id={}",
                etapa, identificadorDeTraza(referencia), estado, Duration.ofNanos(System.nanoTime() - inicio).toMillis(),
                identificadorDeTraza(requestId));
    }

    private static String identificadorDeTraza(String valor) {
        return valor != null && IDENTIFICADOR_DE_TRAZA.matcher(valor).matches() ? valor : "-";
    }

    /**
     * El mensaje y los codigos de un 400 de Mercado Pago, por ejemplo
     * {@code "Invalid users involved [2034]"}. No se loguea el cuerpo entero: solo esos campos, que no
     * llevan datos de la tarjeta.
     */
    private static String motivo(HttpClientErrorException error) {
        try {
            ErrorMp cuerpo = error.getResponseBodyAs(ErrorMp.class);
            if (cuerpo == null || cuerpo.message() == null) {
                return "sin detalle";
            }
            List<String> codigos = cuerpo.cause() == null ? List.of()
                    : cuerpo.cause().stream().map(c -> String.valueOf(c.code())).toList();
            return codigos.isEmpty() ? cuerpo.message() : cuerpo.message() + " " + codigos;
        } catch (RuntimeException cuerpoIlegible) {
            return "sin detalle";
        }
    }

    private Identificacion documento() {
        return new Identificacion(TIPO_DE_DOCUMENTO, documentoDelTitular);
    }

    private static Cobro rechazado(String idTransaccion) {
        return new Cobro(idTransaccion, false, OffsetDateTime.now());
    }

    private static OffsetDateTime fecha(OffsetDateTime preferida, OffsetDateTime alternativa) {
        if (preferida != null) {
            return preferida;
        }
        return alternativa != null ? alternativa : OffsetDateTime.now();
    }

    // ---- Contrato de la API de Mercado Pago (snake_case, su vocabulario) ----

    record Identificacion(String type, String number) {
    }

    record Titular(String name, Identificacion identification) {
    }

    record PedidoDeToken(
            @JsonProperty("card_number") String numero,
            @JsonProperty("expiration_month") int mes,
            @JsonProperty("expiration_year") int anio,
            @JsonProperty("security_code") String codigoDeSeguridad,
            Titular cardholder) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TokenMp(String id) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MedioDePagoMp(String id) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MediosDePagoMp(List<MedioDePagoMp> results) {
    }

    record Pagador(String email, Identificacion identification) {
    }

    record PedidoDePago(
            @JsonProperty("transaction_amount") BigDecimal monto,
            String token,
            String description,
            int installments,
            @JsonProperty("payment_method_id") String marca,
            Pagador payer,
            @JsonProperty("external_reference") String referencia,
            @JsonProperty("binary_mode") boolean binario) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PagoMp(
            long id,
            String status,
            @JsonProperty("status_detail") String detalle,
            @JsonProperty("date_approved") OffsetDateTime fechaDeAprobacion,
            @JsonProperty("date_created") OffsetDateTime fechaDeCreacion) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CausaMp(Object code) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ErrorMp(String message, List<CausaMp> cause) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ReembolsoMp(
            long id,
            String status,
            @JsonProperty("date_created") OffsetDateTime fechaDeCreacion) {
    }
}
