package com.passly.pagos.internal.proveedores;

import com.passly.pagos.dto.DatosDeTarjetaDTO;
import com.passly.pagos.dto.SolicitudDeCobroDTO;
import com.passly.pagos.internal.ProveedorDePago.Cobro;
import com.passly.pagos.internal.ProveedorDePago.Reversion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.never;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withUnauthorizedRequest;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;

/**
 * PAS-62: el adapter de Mercado Pago contra un servidor HTTP simulado ({@code MockRestServiceServer}),
 * con los pedidos y respuestas de la API real. Sin red ni credenciales.
 */
class ProveedorMercadoPagoTest {

    private static final String API = "https://api.mercadopago.com";
    private static final String REFERENCIA = "6b1f0c9e-3a52-4d7e-9a1d-2f8c5e7b4a10";
    private static final String MASTERCARD_DE_PRUEBA = "5031755734530604";

    private MockRestServiceServer mercadoPago;
    private ProveedorMercadoPago proveedor;

    @BeforeEach
    void armar() {
        RestClient.Builder builder = RestClient.builder();
        mercadoPago = MockRestServiceServer.bindTo(builder).build();
        RestClient api = ProveedorMercadoPago.cliente(builder, API, "TEST-token-secreto", "TEST-clave-publica");
        proveedor = new ProveedorMercadoPago(api, "TEST-clave-publica", ProveedorMercadoPago.EMAIL_DEL_PAGADOR, "12345678");
    }

    @Test
    void tokenizaLaTarjetaYCobraConElTokenLaMarcaYLaClaveDeIdempotencia() {
        esperarToken();
        mercadoPago.expect(requestTo(API + "/v1/payments"))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer TEST-token-secreto"))
                .andExpect(header("X-Idempotency-Key", REFERENCIA))
                .andExpect(jsonPath("$.token").value("tok-1"))
                .andExpect(jsonPath("$.transaction_amount").value(1500.5))
                .andExpect(jsonPath("$.payment_method_id").value("master"))
                .andExpect(jsonPath("$.installments").value(1))
                .andExpect(jsonPath("$.binary_mode").value(true))
                .andExpect(jsonPath("$.external_reference").value(REFERENCIA))
                .andExpect(jsonPath("$.payer.email").value("passly-comprador-prueba@example.com"))
                .andExpect(jsonPath("$.payer.identification.number").value("12345678"))
                .andRespond(pago("""
                        {"id": 123456789, "status": "approved", "status_detail": "accredited",
                         "date_approved": "2026-11-29T13:00:05.000-04:00",
                         "date_created": "2026-11-29T13:00:00.000-04:00", "otro_campo": true}"""));

        Cobro cobro = proveedor.cobrar(solicitud(MASTERCARD_DE_PRUEBA, "APRO"));

        assertThat(cobro.aprobado()).isTrue();
        assertThat(cobro.idTransaccion()).isEqualTo("123456789");
        assertThat(cobro.fecha()).isEqualTo(OffsetDateTime.parse("2026-11-29T13:00:05-04:00"));
        mercadoPago.verify();
    }

    @Test
    void unPagoRechazadoVuelveComoCobroNoAprobadoConSuId() {
        esperarToken();
        mercadoPago.expect(requestTo(API + "/v1/payments"))
                .andRespond(pago("""
                        {"id": 987, "status": "rejected", "status_detail": "cc_rejected_other_reason",
                         "date_created": "2026-11-29T13:00:00.000-04:00"}"""));

        Cobro cobro = proveedor.cobrar(solicitud(MASTERCARD_DE_PRUEBA, "OTHE"));

        assertThat(cobro.aprobado()).isFalse();
        assertThat(cobro.idTransaccion()).isEqualTo("987");
        assertThat(cobro.fecha()).isEqualTo(OffsetDateTime.parse("2026-11-29T13:00:00-04:00"));
    }

    @Test
    void siMercadoPagoNoAceptaLosDatosDeLaTarjetaEsUnRechazoYNoSeIntentaElPago() {
        esperarMedioDePago("503175", "{\"results\": [{\"id\": \"master\"}]}");
        mercadoPago.expect(requestTo(API + "/v1/card_tokens?public_key=TEST-clave-publica"))
                .andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON)
                        .body("{\"message\":\"invalid card_number\"}"));
        mercadoPago.expect(never(), requestTo(API + "/v1/payments"));

        Cobro cobro = proveedor.cobrar(solicitud(MASTERCARD_DE_PRUEBA, "APRO"));

        assertThat(cobro.aprobado()).isFalse();
        assertThat(cobro.idTransaccion()).isEqualTo("mp-datos-invalidos");
        mercadoPago.verify();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void unPagadorInvalidoEsRechazoYElLogDiceLoQueContestoMercadoPago(CapturedOutput log) {
        // DEF-021: con el pagador viejo (@testuser.com) el sandbox respondia esto a todo pago.
        esperarToken();
        mercadoPago.expect(requestTo(API + "/v1/payments"))
                .andRespond(withBadRequest().contentType(MediaType.APPLICATION_JSON).body("""
                        {"message": "Invalid users involved", "error": "bad_request", "status": 400,
                         "cause": [{"code": 2034, "description": "Invalid users involved"}]}"""));

        Cobro cobro = proveedor.cobrar(solicitud(MASTERCARD_DE_PRUEBA, "APRO"));

        assertThat(cobro.aprobado()).isFalse();
        assertThat(cobro.idTransaccion()).isEqualTo("mp-datos-invalidos");
        assertThat(log).contains("Invalid users involved [2034]")
                .doesNotContain(MASTERCARD_DE_PRUEBA).doesNotContain("TEST-token-secreto");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void unCuerpoDeErrorIlegibleNoRompeElRechazo(CapturedOutput log) {
        esperarToken();
        mercadoPago.expect(requestTo(API + "/v1/payments"))
                .andRespond(withBadRequest().contentType(MediaType.TEXT_PLAIN).body("no es json"));

        Cobro cobro = proveedor.cobrar(solicitud(MASTERCARD_DE_PRUEBA, "APRO"));

        assertThat(cobro.aprobado()).isFalse();
        assertThat(log).contains("respondio 400 (sin detalle)");
    }

    @Test
    void unBinSinMedioDePagoSeRechazaSinTokenizarLaTarjeta() {
        esperarMedioDePago("601100", "{\"results\": []}");
        mercadoPago.expect(never(), anything());

        Cobro cobro = proveedor.cobrar(solicitud("6011000990139424", "APRO"));

        assertThat(cobro.aprobado()).isFalse();
        assertThat(cobro.idTransaccion()).isEqualTo("mp-medio-no-soportado");
        mercadoPago.verify();
    }

    @Test
    void elMedioDePagoEsElQueDiceMercadoPagoNoElPrefijo() {
        esperarMedioDePago("400276", "{\"results\": [{\"id\": \"debvisa\", \"payment_type_id\": \"debit_card\"}]}");
        mercadoPago.expect(requestTo(API + "/v1/card_tokens?public_key=TEST-clave-publica"))
                .andRespond(pago("{\"id\": \"tok-2\"}"));
        mercadoPago.expect(requestTo(API + "/v1/payments"))
                .andExpect(jsonPath("$.payment_method_id").value("debvisa"))
                .andRespond(pago("{\"id\": 1, \"status\": \"approved\"}"));

        Cobro cobro = proveedor.cobrar(solicitud("4002768694395619", "APRO"));

        assertThat(cobro.aprobado()).isTrue();
        assertThat(cobro.fecha()).isNotNull();
        mercadoPago.verify();
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void unaCaidaDeMercadoPagoMantieneLaExcepcionYRegistraLaEtapa(CapturedOutput salida) {
        esperarToken();
        mercadoPago.expect(requestTo(API + "/v1/payments"))
                .andRespond(withServerError().header("X-Request-Id", "mp-prueba-500"));

        assertThatThrownBy(() -> proveedor.cobrar(solicitud(MASTERCARD_DE_PRUEBA, "APRO")))
                .isInstanceOf(HttpServerErrorException.class);
        assertThat(salida.getOut())
                .contains("etapa=buscar_medio referencia=" + REFERENCIA + " http=200")
                .contains("etapa=tokenizar referencia=" + REFERENCIA + " http=200")
                .containsPattern("etapa=crear_pago referencia=" + REFERENCIA + " http=500 duracion_ms=\\d+ request_id=mp-prueba-500")
                .doesNotContain(MASTERCARD_DE_PRUEBA, "tok-1", "TEST-token-secreto", "TEST-clave-publica");
    }

    @Test
    void credencialesInvalidasNoSonUnRechazoDeTarjeta() {
        mercadoPago.expect(requestTo(API + "/v1/payment_methods/search?public_key=TEST-clave-publica&bins=503175"))
                .andRespond(withUnauthorizedRequest());

        // Un 401 es un problema nuestro, no de la tarjeta: 503, no 402.
        assertThatThrownBy(() -> proveedor.cobrar(solicitud(MASTERCARD_DE_PRUEBA, "APRO")))
                .isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    @Test
    void revierteConUnaDevolucionTotalIdempotente() {
        mercadoPago.expect(requestTo(API + "/v1/payments/123456789/refunds"))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer TEST-token-secreto"))
                .andExpect(header("X-Idempotency-Key", "reversion-" + REFERENCIA))
                .andRespond(pago("""
                        {"id": 555, "payment_id": 123456789, "status": "approved",
                         "date_created": "2026-11-29T13:05:00.000-04:00"}"""));

        Reversion reversion = proveedor.revertir("123456789", REFERENCIA);

        assertThat(reversion.idReversion()).isEqualTo("555");
        assertThat(reversion.fecha()).isEqualTo(OffsetDateTime.parse("2026-11-29T13:05:00-04:00"));
        mercadoPago.verify();
    }

    @Test
    void sinCredencialesNoArrancaYElMensajeNoMuestraNingunValor() {
        assertThatThrownBy(() -> ProveedorMercadoPago.cliente(RestClient.builder(), API, "", "TEST-clave"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PASSLY_MERCADOPAGO_ACCESS_TOKEN")
                .hasMessageNotContaining("TEST-clave");
        assertThatThrownBy(() -> ProveedorMercadoPago.cliente(RestClient.builder(), API, "TEST-token", " "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("TEST-token");
    }

    @Test
    void elProveedorSeLlamaMercadoPago() {
        assertThat(proveedor.nombre()).isEqualTo("mercadopago");
    }

    private void esperarToken() {
        esperarMedioDePago("503175", "{\"results\": [{\"id\": \"master\", \"payment_type_id\": \"credit_card\"}]}");
        mercadoPago.expect(requestTo(API + "/v1/card_tokens?public_key=TEST-clave-publica"))
                .andExpect(method(POST))
                .andExpect(jsonPath("$.card_number").value(MASTERCARD_DE_PRUEBA))
                .andExpect(jsonPath("$.expiration_month").value(11))
                .andExpect(jsonPath("$.expiration_year").value(2030))
                .andExpect(jsonPath("$.security_code").value("123"))
                .andExpect(jsonPath("$.cardholder.identification.type").value("DNI"))
                .andRespond(pago("{\"id\": \"tok-1\", \"first_six_digits\": \"503175\"}"));
    }

    private void esperarMedioDePago(String bin, String json) {
        mercadoPago.expect(requestTo(API + "/v1/payment_methods/search?public_key=TEST-clave-publica&bins=" + bin))
                .andExpect(method(GET))
                .andExpect(header("Authorization", "Bearer TEST-token-secreto"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private static org.springframework.test.web.client.ResponseCreator pago(String json) {
        return withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body(json);
    }

    private static SolicitudDeCobroDTO solicitud(String numero, String titular) {
        return new SolicitudDeCobroDTO(new BigDecimal("1500.50"), "ARS", REFERENCIA,
                new DatosDeTarjetaDTO(numero, titular, "11/30", "123"));
    }
}
