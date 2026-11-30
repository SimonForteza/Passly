package com.passly.mensajeria;

import com.github.dockerjava.api.model.ExposedPort;
import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSContext;
import jakarta.jms.JMSException;
import jakarta.jms.JMSRuntimeException;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import java.nio.file.Path;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@Testcontainers(disabledWithoutDocker = true)
class ArtemisContainerIntegrationTest {
    private static final String USUARIO = "passly";
    private static final String CLAVE = "passly-broker-test";
    private static final String ORDEN = "orden.pagada";
    private static final String TICKETS = "ticket.emitido";
    private static final String ACCESOS = TICKETS + "::accesos.ticket.emitido";
    private static final String NOTIFICACIONES = TICKETS + "::notificaciones.ticket.emitido";

    @Container
    static final GenericContainer<?> artemis = new GenericContainer<>(DockerImageName.parse("apache/artemis:2.53.0-alpine"))
            .withEnv("ARTEMIS_USER", USUARIO)
            .withEnv("ARTEMIS_PASSWORD", CLAVE)
            .withEnv("ANONYMOUS_LOGIN", "false")
            .withExposedPorts(61616)
            .withCopyFileToContainer(MountableFile.forHostPath(Path.of("../infra/artemis/broker.xml")),
                    "/var/lib/artemis-instance/etc-override/broker.xml")
            .waitingFor(Wait.forLogMessage(".*AMQ221007: Server is now active.*\\n", 1));

    @Test
    void conservaColaYDosSuscripcionesTrasReinicioYEnviaFallosADlq() throws JMSException {
        try (var fabrica = new ActiveMQConnectionFactory(url(artemis.getMappedPort(61616)));
                var jms = fabrica.createContext(USUARIO, CLAVE, JMSContext.SESSION_TRANSACTED)) {
            var productor = jms.createProducer().setDeliveryMode(DeliveryMode.PERSISTENT);
            productor.send(jms.createQueue(ORDEN), ORDEN);
            productor.send(jms.createTopic(TICKETS), TICKETS);
            jms.commit();
        }

        // El mismo contenedor vuelve a abrir su journal persistente con los clientes desconectados.
        artemis.getDockerClient().restartContainerCmd(artemis.getContainerId()).exec();

        var puertos = artemis.getDockerClient().inspectContainerCmd(artemis.getContainerId())
                .exec().getNetworkSettings().getPorts();
        int puerto = Integer.parseInt(puertos.getBindings().get(ExposedPort.tcp(61616))[0].getHostPortSpec());
        try (var fabrica = new ActiveMQConnectionFactory(url(puerto))) {
            await().atMost(Duration.ofSeconds(45)).ignoreException(JMSRuntimeException.class).until(() -> {
                try (var jms = fabrica.createContext(USUARIO, CLAVE)) {
                    jms.start();
                    return true;
                }
            });
            try (var jms = fabrica.createContext(USUARIO, CLAVE, JMSContext.SESSION_TRANSACTED);
                    var ordenes = jms.createConsumer(jms.createQueue(ORDEN));
                    var accesos = jms.createConsumer(jms.createQueue(ACCESOS));
                    var notificaciones = jms.createConsumer(jms.createQueue(NOTIFICACIONES));
                    var dlq = jms.createConsumer(jms.createQueue("DLQ"))) {
                assertThat(ordenes.receiveBody(String.class, 5000)).isEqualTo(ORDEN);
                assertThat(accesos.receiveBody(String.class, 5000)).isEqualTo(TICKETS);
                assertThat(notificaciones.receiveBody(String.class, 5000)).isEqualTo(TICKETS);
                jms.commit();

                String fallido = "evento de prueba rechazado";
                jms.createProducer().send(jms.createTopic(TICKETS), fallido);
                jms.commit();
                for (int intento = 1; intento <= 3; intento++) {
                    var mensaje = notificaciones.receive(10000);
                    assertThat(mensaje).isNotNull();
                    assertThat(mensaje.getIntProperty("JMSXDeliveryCount")).isEqualTo(intento);
                    jms.rollback();
                }
                assertThat(dlq.receiveBody(String.class, 10000)).isEqualTo(fallido);
                jms.commit();
            }
        }
    }

    private static String url(int puerto) {
        return "tcp://" + artemis.getHost() + ":" + puerto
                + "?callTimeout=10000&initialConnectAttempts=0&reconnectAttempts=0";
    }
}
