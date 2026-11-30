package com.passly.facturacion;

import org.apache.activemq.artemis.api.core.QueueConfiguration;
import org.apache.activemq.artemis.api.core.RoutingType;
import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.server.ActiveMQServer;
import org.apache.activemq.artemis.core.server.ActiveMQServers;
import org.apache.activemq.artemis.core.settings.impl.AddressSettings;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jms.core.JmsTemplate;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import java.time.Duration;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT, properties = {
    "server.port=18083",
    "passly.pagos.pasarela.base-url=http://localhost:18083",
    "spring.artemis.broker-url=tcp://127.0.0.1:61618",
    "spring.artemis.user=", "spring.artemis.password=",
    "passly.facturacion.consumidor-activo=true",
    "passly.mensajeria.consumidores-ticket-activos=false",
    "passly.mensajeria.intervalo-ms=100"
})
@Import(MensajeriaIntegrationTest.Broker.class)
class MensajeriaIntegrationTest {
    private static final String CAE = "12345678901234";
    private static final String CAE_XML = "<a:AutorizarResponse><a:cae>" + CAE + "</a:cae></a:AutorizarResponse>";
    private static final Pattern ORDEN = Pattern.compile("<(?:\\w+:)?ordenId>([0-9]+)</(?:\\w+:)?ordenId>");
    private static final ConcurrentHashMap<Long, String> RESPUESTAS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Integer> SOLICITUDES = new ConcurrentHashMap<>();
    private static final HttpServer AFIP = iniciarAfip();

    @DynamicPropertySource
    static void configurarAfip(DynamicPropertyRegistry propiedades) {
        propiedades.add("passly.facturacion.afip-url", () -> "http://127.0.0.1:" + AFIP.getAddress().getPort() + "/afip");
    }

    @AfterAll
    static void detenerAfip() {
        AFIP.stop(0);
    }

    private static HttpServer iniciarAfip() {
        try {
            HttpServer servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            servidor.createContext("/afip", intercambio -> {
                try (intercambio) {
                    var orden = ORDEN.matcher(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    if (!orden.find()) {
                        intercambio.sendResponseHeaders(400, -1);
                        return;
                    }
                    long id = Long.parseLong(orden.group(1));
                    SOLICITUDES.merge(id, 1, Integer::sum);
                    String respuesta = RESPUESTAS.getOrDefault(id, CAE_XML);
                    String declaracion = respuesta.equals("DTD") ? "<!DOCTYPE Envelope>" : "";
                    String cuerpo = respuesta.equals("DTD") ? CAE_XML : respuesta;
                    String xml = declaracion + """
                            <s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" xmlns:a="urn:passly:afip:v1">
                            <s:Body>%s</s:Body></s:Envelope>
                            """.formatted(cuerpo);
                    byte[] bytes = xml.getBytes(StandardCharsets.UTF_8);
                    intercambio.getResponseHeaders().set("Content-Type", "text/xml; charset=utf-8");
                    intercambio.sendResponseHeaders(cuerpo.contains("<s:Fault>") ? 500 : 200, bytes.length);
                    intercambio.getResponseBody().write(bytes);
                }
            });
            servidor.start();
            return servidor;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Broker {
        @Bean(initMethod = "start", destroyMethod = "stop")
        ActiveMQServer brokerDePrueba() throws Exception {
            var config = new ConfigurationImpl().setPersistenceEnabled(false).setSecurityEnabled(false)
                    .addAcceptorConfiguration("test", "tcp://127.0.0.1:61618");
            config.addQueueConfiguration(QueueConfiguration.of("orden.pagada").setRoutingType(RoutingType.ANYCAST));
            config.addQueueConfiguration(QueueConfiguration.of("DLQ").setRoutingType(RoutingType.ANYCAST));
            config.addAddressSetting("#", new AddressSettings().setMaxDeliveryAttempts(3)
                    .setRedeliveryDelay(100).setDeadLetterAddress(org.apache.activemq.artemis.api.core.SimpleString.of("DLQ")));
            return ActiveMQServers.newActiveMQServer(config);
        }
    }
    @Autowired JmsTemplate jms;
    @Autowired JdbcTemplate jdbc;
    @Autowired org.springframework.jms.config.JmsListenerEndpointRegistry listeners;
    @Autowired ActiveMQServer broker;
    @Autowired org.springframework.web.context.WebApplicationContext context;
    @Autowired com.passly.usuarios.UsuarioService usuarios;
    @Autowired com.passly.productoras.ProductoraService productoras;
    @Autowired com.passly.eventos.EventoService eventos;
    @Autowired com.passly.facturacion.internal.negocio.ClienteAfip clienteAfip;

    /**
     * DEF-008: el circuit breaker de AFIP es uno solo para todo el contexto. Las fallas que
     * provocan a proposito los tests de esta clase, sumadas a las llamadas por mensajes que otras
     * clases dejaron pendientes en el outbox, podian abrirlo y dejar sin factura al test
     * siguiente. Cada test arranca con el circuito cerrado y sin historial.
     */
    @BeforeEach
    void cerrarElCircuitoDeAfip() {
        Object cliente = AopTestUtils.getUltimateTargetObject(clienteAfip);
        ((CircuitBreaker) ReflectionTestUtils.getField(cliente, "circuito")).reset();
    }

    @Test
    void compraConfirmadaEsperaEnElBrokerHastaReactivarConsumidor() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        var comprador = usuarios.registrarUsuario(new com.passly.usuarios.dto.CrearUsuarioRequest(
                "compra-" + sufijo + "@test.com", "Comprador", "password123", com.passly.usuarios.Rol.COMPRADOR));
        var organizador = usuarios.registrarUsuario(new com.passly.usuarios.dto.CrearUsuarioRequest(
                "organiza-" + sufijo + "@test.com", "Organizador", "password123", com.passly.usuarios.Rol.ORGANIZADOR));
        var productora = productoras.crearProductora(new com.passly.productoras.dto.CrearProductoraRequest(
                "Mensajeria " + sufijo, null, null, null), organizador.id());
        var evento = eventos.crearEvento(new com.passly.eventos.dto.CrearEventoRequest(productora.id(),
                "Prueba JMS", "Compra real", java.time.OffsetDateTime.now().plusDays(3), "Puerta 1",
                java.util.List.of(new com.passly.eventos.dto.CrearTipoEntradaRequest("General", java.math.BigDecimal.TEN, 10))), organizador.id());
        eventos.publicarEvento(evento.id(), organizador.id());
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(context)
                .apply(org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity()).build();
        var actor = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .user(comprador.id().toString()).roles("COMPRADOR");
        var sesion = new org.springframework.mock.web.MockHttpSession();
        var listener = listeners.getListenerContainer("facturacion-orden-pagada");
        listener.stop();
        try {
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/ventas/carrito/items")
                    .with(actor).session(sesion).contentType("application/json")
                    .content("{\"idTipoEntrada\":" + evento.tiposEntrada().getFirst().id() + ",\"cantidad\":1}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk());
            String respuesta = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/ventas/ordenes")
                    .with(actor).session(sesion).contentType("application/json")
                    .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                    .content("{\"tarjeta\":{\"numero\":\"4242424242424242\",\"titular\":\"Comprador\",\"vencimiento\":\"12/30\",\"codigoSeguridad\":\"123\"}}"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            long orden = tools.jackson.databind.json.JsonMapper.builder().build().readTree(respuesta).get("id").asLong();
            assertThat(jdbc.queryForObject("select count(*) from facturacion.factura where orden_id=?", Long.class, orden)).isZero();
            await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                    assertThat(broker.locateQueue("orden.pagada").getMessageCount()).isPositive());
            listener.start();
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                    assertThat(jdbc.queryForList("select cae from facturacion.factura where orden_id=? and estado='AUTORIZADA'",
                            String.class, orden)).containsExactly(CAE));
        } finally {
            listener.start();
        }
    }


    @Test
    void configuracionDockerDeclaraColaDurableYDlq() throws Exception {
        var config = new org.apache.activemq.artemis.core.config.impl.FileConfiguration();
        new org.apache.activemq.artemis.core.config.FileDeploymentManager(
                java.nio.file.Path.of("../infra/artemis/broker.xml").toUri().toString())
                .addDeployable(config).readConfiguration();
        assertThat(config.getAddressConfigurations().stream().flatMap(a -> a.getQueueConfigurations().stream()).toList()).anySatisfy(q -> {
            assertThat(q.getName().toString()).isEqualTo("orden.pagada");
            assertThat(q.isDurable()).isTrue();
        });
        assertThat(config.getAddressSettings().get("#").getMaxDeliveryAttempts()).isEqualTo(3);
    }

    @Test
    void mensajeDuplicadoGeneraUnaSolaFactura() {
        long orden = Math.abs(UUID.randomUUID().getMostSignificantBits() >>> 1);
        String mensaje = "{\"idOrden\":" + orden + ",\"idComprador\":1,\"total\":10,\"cobradaEn\":\"2026-10-18T20:00:00Z\"}";
        jms.convertAndSend("orden.pagada", mensaje);
        jms.convertAndSend("orden.pagada", mensaje);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(jdbc.queryForObject("select count(*) from facturacion.factura where orden_id=?", Long.class, orden)).isEqualTo(1));
        await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(jdbc.queryForObject("select count(*) from facturacion.factura where orden_id=? and estado='AUTORIZADA' and cae='12345678901234'", Long.class, orden)).isEqualTo(1));
    }

    @Test
    void rechazoFiscalPersisteUnMensajeLimpioSinReintentar() {
        long orden = UUID.randomUUID().getMostSignificantBits() >>> 1;
        RESPUESTAS.put(orden, """
                <s:Fault><faultcode>s:Client</faultcode><faultstring>Detalle interno</faultstring>
                <detail><a:CuitInvalido>Detalle interno</a:CuitInvalido></detail></s:Fault>
                """);
        jms.convertAndSend("orden.pagada", mensajeValido(orden));
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(jdbc.queryForList("select motivo_rechazo from facturacion.factura where orden_id=? and estado='RECHAZADA' and cae is null",
                        String.class, orden)).containsExactly("CUIT inválido"));
        await().during(Duration.ofMillis(500)).atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(SOLICITUDES.get(orden)).isEqualTo(1));
    }

    @Test
    void faultTecnicoRevierteLaFacturaYTerminaEnDlq() {
        verificarFalloReintentable("""
                <s:Fault><faultcode>s:Server</faultcode><faultstring>Error transitorio</faultstring>
                <detail><a:ServicioNoDisponible>Error transitorio</a:ServicioNoDisponible></detail></s:Fault>
                """);
    }

    @Test
    void respuestaConDtdSeRechazaAntesDeAutorizar() {
        verificarFalloReintentable("DTD");
    }

    private void verificarFalloReintentable(String respuesta) {
        long orden = UUID.randomUUID().getMostSignificantBits() >>> 1;
        RESPUESTAS.put(orden, respuesta);
        String mensaje = mensajeValido(orden);
        jms.convertAndSend("orden.pagada", mensaje);
        jms.setReceiveTimeout(500);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(jms.receiveAndConvert("DLQ")).isEqualTo(mensaje));
        assertThat(SOLICITUDES.get(orden)).isEqualTo(3);
        assertThat(jdbc.queryForObject("select count(*) from facturacion.factura where orden_id=?", Long.class, orden)).isZero();
    }

    private static String mensajeValido(long orden) {
        return """
                {"idOrden":%d,"idComprador":1,"total":10,"cobradaEn":"2026-10-18T20:00:00Z"}
                """.formatted(orden);
    }

    @Test
    void mensajeInvalidoReintentaYTerminaEnDlq() {
        String invalido = "{\"idOrden\":-1}";
        jms.convertAndSend("orden.pagada", invalido);
        jms.setReceiveTimeout(500);
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(jms.receiveAndConvert("DLQ")).isEqualTo(invalido));
    }
}
