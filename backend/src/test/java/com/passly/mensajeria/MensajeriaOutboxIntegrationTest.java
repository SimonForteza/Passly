package com.passly.mensajeria;

import com.passly.eventos.EventoService;
import com.passly.eventos.dto.CrearEventoRequest;
import com.passly.eventos.dto.CrearTipoEntradaRequest;
import com.passly.productoras.ProductoraService;
import com.passly.productoras.dto.CrearProductoraRequest;
import com.passly.tickets.TicketService;
import com.passly.tickets.dto.EmitirTicketsRequest;
import com.passly.tickets.dto.LineaDeEmisionDTO;
import com.passly.usuarios.Rol;
import com.passly.usuarios.UsuarioService;
import com.passly.usuarios.dto.CrearUsuarioRequest;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.apache.activemq.artemis.api.core.management.QueueControl;
import org.apache.activemq.artemis.api.core.management.ResourceNames;
import org.apache.activemq.artemis.core.config.FileDeploymentManager;
import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.config.impl.FileConfiguration;
import org.apache.activemq.artemis.core.server.ActiveMQServer;
import org.apache.activemq.artemis.core.server.ActiveMQServers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jms.config.JmsListenerEndpointRegistry;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT, properties = {
        "server.port=18093",
        "passly.pagos.pasarela.base-url=http://localhost:18093",
        "spring.artemis.broker-url=tcp://127.0.0.1:61628?callTimeout=10000&initialConnectAttempts=0&reconnectAttempts=0",
        "spring.artemis.user=", "spring.artemis.password=",
        "passly.facturacion.consumidor-activo=false",
        "passly.mensajeria.publicador-activo=true", "passly.mensajeria.consumidores-ticket-activos=true",
        "passly.mensajeria.intervalo-ms=150",
        "spring.jpa.show-sql=false", "logging.level.org.apache.activemq.audit=ERROR",
        "passly.correo.activo=true", "passly.correo.intervalo-ms=100", "management.health.mail.enabled=false"
})
@Import(MensajeriaOutboxIntegrationTest.Broker.class)
@DirtiesContext
class MensajeriaOutboxIntegrationTest {
    @TempDir static Path almacenamiento;

    @TestConfiguration(proxyBeanMethods = false)
    static class Broker {
        @Bean(initMethod = "start", destroyMethod = "stop")
        ActiveMQServer brokerDePrueba() throws Exception {
            var topologia = new FileConfiguration();
            new FileDeploymentManager(Path.of("../infra/artemis/broker.xml").toUri().toString())
                    .addDeployable(topologia).readConfiguration();
            var config = new ConfigurationImpl();
            config.setPersistenceEnabled(true).setSecurityEnabled(false)
                    .setJournalType(org.apache.activemq.artemis.core.server.JournalType.NIO)
                    .setJournalDirectory(almacenamiento.resolve("journal").toString())
                    .setBindingsDirectory(almacenamiento.resolve("bindings").toString())
                    .setPagingDirectory(almacenamiento.resolve("paging").toString())
                    .setLargeMessagesDirectory(almacenamiento.resolve("large").toString());
            config.addAcceptorConfiguration("prueba", "tcp://127.0.0.1:61628");
            topologia.getAddressConfigurations().forEach(config::addAddressConfiguration);
            topologia.getAddressSettings().forEach(config::addAddressSetting);
            config.getAddressSettings().get("#").setRedeliveryDelay(150);
            return ActiveMQServers.newActiveMQServer(config);
        }
    }

    @Autowired ActiveMQServer broker;
    @Autowired JmsListenerEndpointRegistry listeners;
    @Autowired JdbcTemplate jdbc;
    @Autowired JsonMapper json;
    @Autowired WebApplicationContext web;
    @Autowired TicketService tickets;
    @Autowired ProductoraService productoras;
    @Autowired EventoService eventos;
    @Autowired PlatformTransactionManager tx;
    @Autowired Outbox outbox;
    @MockitoSpyBean UsuarioService usuarios;
    @MockitoBean JavaMailSender smtp;

    @Test
    void rollbackDescartaLosDosEventosYLosTickets() {
        long orden = ordenDePrueba();
        assertThatThrownBy(() -> new TransactionTemplate(tx).executeWithoutResult(status -> {
            tickets.emitirTickets(new EmitirTicketsRequest(orden, null,
                    List.of(new LineaDeEmisionDTO(1L, 1L, "General", 1))));
            outbox.registrar(Outbox.Destino.ORDEN_PAGADA, orden, new OrdenDePrueba(orden));
            throw new IllegalStateException("falla antes del commit");
        })).hasMessage("falla antes del commit");
        assertThat(tickets.listarTicketsDeOrden(orden, null)).isEmpty();
        assertThat(contarOutbox(orden, false)).isZero();
    }

    @Test
    void compraSobreviveCaidaDelBrokerLosSuscriptoresConservanElMensajeYElCorreoReintenta() throws Exception {
        var comprador = usuario("comprador", Rol.COMPRADOR);
        AtomicReference<MimeMessage> entregado = new AtomicReference<>();
        when(smtp.createMimeMessage()).thenAnswer(invocacion -> new MimeMessage(Session.getInstance(new Properties())));
        doAnswer(invocacion -> {
            MimeMessage mensaje = invocacion.getArgument(0);
            if (mensaje.getAllRecipients()[0].toString().equals(comprador.email())) {
                if (entregado.getAndSet(mensaje) == null) {
                    throw new MailSendException("SMTP no disponible");
                }
            }
            return null;
        }).when(smtp).send(any(MimeMessage.class));

        var accesos = listeners.getListenerContainer("accesos-ticket-emitido");
        var notificaciones = listeners.getListenerContainer("notificaciones-ticket-emitido");
        accesos.stop();
        notificaciones.stop();
        broker.stop();
        try {
            long orden = comprar(comprador.id());
            var emitidos = tickets.listarTicketsDeOrden(orden, comprador.id());
            assertThat(emitidos).hasSize(2);
            esperar(() -> assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM mensajeria.outbox
                    WHERE id_orden = ? AND publicado_en IS NULL AND intentos > 0
                    """, Long.class, orden)).isEqualTo(2));
            String mensaje = jdbc.queryForObject("""
                    SELECT cuerpo FROM mensajeria.outbox
                    WHERE destino = 'TICKET_EMITIDO' AND id_orden = ?
                    """, String.class, orden);

            broker.start();
            esperar(() -> {
                assertThat(contarOutbox(orden, true)).isZero();
                assertThat(broker.locateQueue("orden.pagada").getMessageCount()).isPositive();
                assertThat(broker.locateQueue("accesos.ticket.emitido").getMessageCount()).isPositive();
                assertThat(broker.locateQueue("notificaciones.ticket.emitido").getMessageCount()).isPositive();
            });
            // Reproduce la ventana de caída después del commit JMS y antes del commit SQL.
            jdbc.update("""
                    UPDATE mensajeria.outbox SET cuerpo = ?, publicado_en = NULL, proximo_intento = CURRENT_TIMESTAMP
                    WHERE id_orden = ? AND destino = 'TICKET_EMITIDO'
                    """, mensaje, orden);
            esperar(() -> {
                assertThat(contarOutbox(orden, true)).isZero();
                assertThat(broker.locateQueue("notificaciones.ticket.emitido").getMessageCount())
                        .isGreaterThanOrEqualTo(2);
            });
            broker.stop();
            broker.start();
            accesos.start();
            notificaciones.start();

            long correo = esperarCorreo(orden);
            esperar(() -> assertThat(estadoCorreo(correo)).isEqualTo("REINTENTO"));
            jdbc.update("UPDATE notificaciones.correo SET proximo_intento = CURRENT_TIMESTAMP WHERE id = ?", correo);
            esperar(() -> assertThat(estadoCorreo(correo)).isEqualTo("ENVIADO"));
            assertThat(jdbc.queryForObject("SELECT intentos FROM notificaciones.correo WHERE id = ?",
                    Integer.class, correo)).isEqualTo(2);
            // DEF-012: el mail nombra el evento con fecha y lugar, no con su numero interno.
            String texto = jdbc.queryForObject("SELECT cuerpo FROM notificaciones.correo WHERE id = ?",
                    String.class, correo);
            assertThat(texto).contains("Prueba outbox, ").contains(" a las ").contains(", Puerta 1 · General")
                    .doesNotContain("(evento ");

            MimeMultipart mime = (MimeMultipart) entregado.get().getContent();
            assertThat(mime.getCount()).isEqualTo(3);
            for (var ticket : emitidos) {
                String archivo = "entrada-" + ticket.id() + ".png";
                boolean adjuntoCorrecto = false;
                for (int i = 0; i < mime.getCount(); i++) {
                    var adjunto = mime.getBodyPart(i);
                    if (archivo.equals(adjunto.getFileName())) {
                        assertThat(adjunto.getInputStream().readAllBytes()).isEqualTo(Base64.getDecoder().decode(ticket.qrBase64()));
                        adjuntoCorrecto = true;
                    }
                }
                assertThat(adjuntoCorrecto).isTrue();
                esperar(() -> assertThat(jdbc.queryForObject("""
                        SELECT count(*) FROM accesos.ticket_precargado WHERE id_ticket = ? AND id_evento = ?
                        """, Long.class, ticket.id(), ticket.idEvento())).isEqualTo(1));
            }
            esperar(() -> assertThat(broker.locateQueue("notificaciones.ticket.emitido").getMessageCount()).isZero());
            assertThat(jdbc.queryForObject("SELECT count(*) FROM notificaciones.correo WHERE asunto = ?",
                    Long.class, asunto(orden))).isEqualTo(1);
        } finally {
            if (!broker.isStarted()) {
                broker.start();
            }
            accesos.start();
            notificaciones.start();
        }
    }

    @Test
    void errorDelSuscriptorVaADlqYSePuedeRedirigirTrasLaRecuperacion() throws Exception {
        var comprador = usuario("redrive", Rol.COMPRADOR);
        when(smtp.createMimeMessage()).thenAnswer(invocacion -> new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new IllegalStateException("consulta no disponible")).when(usuarios).consultarUsuario(comprador.id());
        long orden = ordenDePrueba();
        long eventoOutbox = new TransactionTemplate(tx).execute(status -> {
            tickets.emitirTickets(new EmitirTicketsRequest(orden, comprador.id(),
                    List.of(new LineaDeEmisionDTO(1L, 1L, "General", 1))));
            return jdbc.queryForObject("""
                    SELECT id FROM mensajeria.outbox
                    WHERE id_orden = ?
                    """, Long.class, orden);
        });
        var dlq = (QueueControl) broker.getManagementService().getResource(ResourceNames.QUEUE + "DLQ");
        String filtro = "passlyEventoId = " + eventoOutbox;
        esperar(() -> assertThat(dlq.countMessages(filtro)).isEqualTo(1));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM notificaciones.entrega_orden WHERE id_orden = ?",
                Long.class, orden)).isZero();
        var ticket = tickets.listarTicketsDeOrden(orden, comprador.id()).getFirst();
        esperar(() -> assertThat(jdbc.queryForObject("SELECT count(*) FROM accesos.ticket_precargado WHERE id_ticket = ?",
                Long.class, ticket.id())).isEqualTo(1));
        org.mockito.Mockito.doCallRealMethod().when(usuarios).consultarUsuario(comprador.id());
        assertThat(dlq.retryMessages(filtro)).isEqualTo(1);

        long correo = esperarCorreo(orden);
        esperar(() -> assertThat(estadoCorreo(correo)).isEqualTo("ENVIADO"));
    }

    private long comprar(long comprador) throws Exception {
        var organizador = usuario("organizador", Rol.ORGANIZADOR);
        var productora = productoras.crearProductora(new CrearProductoraRequest(
                "Mensajería " + UUID.randomUUID(), null, null, null), organizador.id());
        var evento = eventos.crearEvento(new CrearEventoRequest(productora.id(), "Prueba outbox", "Compra de prueba",
                OffsetDateTime.now().plusDays(3), "Puerta 1",
                List.of(new CrearTipoEntradaRequest("General", BigDecimal.TEN, 10))), organizador.id());
        eventos.publicarEvento(evento.id(), organizador.id());

        var mvc = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        var actor = user(Long.toString(comprador)).roles("COMPRADOR");
        var sesion = new MockHttpSession();
        mvc.perform(post("/api/ventas/carrito/items").with(actor).session(sesion).contentType("application/json")
                .content("{\"idTipoEntrada\":" + evento.tiposEntrada().getFirst().id() + ",\"cantidad\":2}"))
                .andExpect(status().isOk());
        String respuesta = mvc.perform(post("/api/ventas/ordenes").with(actor).session(sesion).contentType("application/json")
                .header("Idempotency-Key", java.util.UUID.randomUUID().toString())
                .content("""
                        {"tarjeta":{"numero":"4242424242424242","titular":"Comprador","vencimiento":"12/30","codigoSeguridad":"123"}}
                        """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(respuesta).get("id").asLong();
    }

    private Long contarOutbox(long orden, boolean soloPendientes) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM mensajeria.outbox
                WHERE id_orden = ? AND (NOT ? OR publicado_en IS NULL)
                """, Long.class, orden, soloPendientes);
    }

    private long esperarCorreo(long orden) {
        esperar(() -> assertThat(jdbc.queryForObject("SELECT count(*) FROM notificaciones.correo WHERE asunto = ?",
                Long.class, asunto(orden))).isEqualTo(1));
        return jdbc.queryForObject("SELECT id FROM notificaciones.correo WHERE asunto = ?", Long.class, asunto(orden));
    }

    private String estadoCorreo(long correo) {
        return jdbc.queryForObject("SELECT estado FROM notificaciones.correo WHERE id = ?", String.class, correo);
    }

    private static String asunto(long orden) {
        return "Tus entradas de Passly · orden " + orden;
    }

    private com.passly.usuarios.dto.UsuarioDTO usuario(String prefijo, Rol rol) {
        return usuarios.registrarUsuario(new CrearUsuarioRequest(prefijo + "-" + UUID.randomUUID() + "@example.test",
                prefijo, "password123", rol));
    }

    private static long ordenDePrueba() {
        return UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
    }

    private static void esperar(org.awaitility.core.ThrowingRunnable verificacion) {
        await().atMost(Duration.ofSeconds(40)).untilAsserted(verificacion);
    }

    private record OrdenDePrueba(long idOrden) {}
}
