package com.passly.pagos.internal.pasarelamock;

import com.passly.pagos.internal.RespuestaExternaDeCobro;
import com.passly.pagos.internal.RespuestaExternaDeReversion;
import com.passly.pagos.internal.SolicitudExternaDeCobro;
import com.passly.pagos.internal.SolicitudExternaDeReversion;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Standin de la pasarela de pago externa: simula lo que responderia un proveedor real (Mercado
 * Pago, Stripe) sobre HTTP real, no un stub en memoria.
 *
 * <p><b>Por que un controller propio y no WireMock/Testcontainers:</b> cero dependencias nuevas,
 * corre dentro del mismo proceso que ya se levanta para la demo, y {@code PagoServiceImpl} le
 * habla por {@link org.springframework.web.client.RestClient} exactamente como le hablaria a un
 * proveedor real — la unica diferencia entre esto y produccion es el valor de
 * {@code passly.pagos.pasarela.base-url} (ver {@code internal.ConfiguracionDePagos}). Es el mismo
 * criterio que CLAUDE.md aplica a AFIP: mockear el endpoint en vez de pelear con un proveedor
 * real o con certificados de homologacion.
 *
 * <p><b>Convenciones de tarjetas de prueba tomadas de pasarelas reales (Stripe):</b> el numero
 * {@code 4000000000000002} simula un rechazo y {@code 4000000000000119} simula que la pasarela no
 * responde (503) — para poder demostrar los dos caminos de error sin depender del azar. Cualquier
 * otro numero se aprueba.
 *
 * <p><b>Modo lento (PAS-52):</b> {@code 4000000000000051} hace que la pasarela tarde
 * {@code passly.pagos.mock.demora-lenta} (8 s por defecto) antes de aprobar. Sirve para mostrar en
 * vivo que a los 5 s Passly corta, muestra el fallback y deja el carrito intacto. Tambien se puede
 * poner lenta para <i>todas</i> las tarjetas con {@code passly.pagos.mock.siempre-lenta=true}
 * (variable {@code PASSLY_PASARELA_MOCK_SIEMPRE_LENTA}), por ejemplo para abrir el circuit breaker.
 *
 * <p><b>Tarjetas del sandbox de Mercado Pago:</b> el mock tambien acepta las tarjetas de prueba
 * que publica Mercado Pago (Mastercard {@code 5031 7557 3453 0604}, Visa
 * {@code 4509 9535 6623 3704} y Amex {@code 3711 803032 57522}) y, como el sandbox, decide por el
 * titular: {@code APRO} aprueba y cualquier otro ({@code OTHE}, {@code FUND}, {@code SECU}...)
 * rechaza. Tardan {@code passly.pagos.mock.demora-sandbox-mp} (1,5 s por defecto), lo que tarda el
 * sandbox en un dia normal. Asi el mismo flujo se prueba con el proveedor {@code mercadopago} o con
 * este mock, sin depender de que el sandbox este estable (ver docs/mercado-pago.md).
 *
 * <p>Vive en su propio sub-paquete de {@code internal}, distinto de {@code internal.web}: no es
 * la API de Passly, es la simulacion de la API de otro. Que este dentro de {@code pagos} y no en
 * un modulo aparte es deliberado — no le agrega superficie de contacto al grafo de Spring
 * Modulith, porque {@code PagoServiceImpl} le habla por red, no por un import de Java.
 */
@RestController
@RequestMapping("/mock/pasarela-pago")
class MockPasarelaDePagoController {

    private static final String TARJETA_RECHAZADA = "4000000000000002";
    private static final String TARJETA_PASARELA_CAIDA = "4000000000000119";
    private static final String TARJETA_PASARELA_LENTA = "4000000000000051";
    private static final Set<String> TARJETAS_SANDBOX_MP = Set.of(
            "5031755734530604", "4509953566233704", "371180303257522");
    private static final String TITULAR_QUE_APRUEBA = "APRO";

    private final Duration demoraLenta;
    private final boolean siempreLenta;
    private final Duration demoraSandboxMp;

    MockPasarelaDePagoController(
            @Value("${passly.pagos.mock.demora-lenta:8s}") Duration demoraLenta,
            @Value("${passly.pagos.mock.siempre-lenta:false}") boolean siempreLenta,
            @Value("${passly.pagos.mock.demora-sandbox-mp:1500ms}") Duration demoraSandboxMp
    ) {
        this.demoraLenta = demoraLenta;
        this.siempreLenta = siempreLenta;
        this.demoraSandboxMp = demoraSandboxMp;
    }

    /**
     * Una reversion no manda tarjeta, asi que la convencion de "tarjeta magica" no aplica: la
     * marca magica para simular que la pasarela esta caida durante una reversion es el propio
     * id de transaccion externa del cobro que se intenta revertir.
     */
    private static final String TRANSACCION_PASARELA_CAIDA_EN_REVERSION = "ext-pasarela-caida";

    @PostMapping("/cobros")
    ResponseEntity<RespuestaExternaDeCobro> cobrar(@RequestBody SolicitudExternaDeCobro solicitud) {
        if (TARJETA_PASARELA_CAIDA.equals(solicitud.cardNumber())) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }
        boolean tarjetaDelSandboxMp = TARJETAS_SANDBOX_MP.contains(solicitud.cardNumber());
        if (siempreLenta || TARJETA_PASARELA_LENTA.equals(solicitud.cardNumber())) {
            demorar(demoraLenta);
        } else if (tarjetaDelSandboxMp) {
            demorar(demoraSandboxMp);
        }

        boolean rechazada = tarjetaDelSandboxMp
                ? !TITULAR_QUE_APRUEBA.equals(titular(solicitud))
                : TARJETA_RECHAZADA.equals(solicitud.cardNumber());
        String estado = rechazada ? "DECLINED" : "APPROVED";
        RespuestaExternaDeCobro respuesta = new RespuestaExternaDeCobro(
                "ext-" + UUID.randomUUID(), estado, OffsetDateTime.now());

        return ResponseEntity.ok(respuesta);
    }

    @PostMapping("/cobros/{idTransaccionExterna}/reversion")
    ResponseEntity<RespuestaExternaDeReversion> revertir(
            @PathVariable String idTransaccionExterna,
            @RequestBody SolicitudExternaDeReversion solicitud
    ) {
        if (TRANSACCION_PASARELA_CAIDA_EN_REVERSION.equals(idTransaccionExterna)) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
        }

        RespuestaExternaDeReversion respuesta = new RespuestaExternaDeReversion(
                "rev-" + UUID.randomUUID(), "REVERSED", OffsetDateTime.now());

        return ResponseEntity.ok(respuesta);
    }

    private static String titular(SolicitudExternaDeCobro solicitud) {
        return solicitud.cardHolder() == null ? "" : solicitud.cardHolder().trim().toUpperCase(Locale.ROOT);
    }

    private static void demorar(Duration demora) {
        if (demora.isZero()) {
            return;
        }
        try {
            Thread.sleep(demora);
        } catch (InterruptedException interrumpido) {
            Thread.currentThread().interrupt();
        }
    }
}
