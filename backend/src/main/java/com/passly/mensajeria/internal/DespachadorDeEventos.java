package com.passly.mensajeria.internal;

import com.passly.mensajeria.Outbox.Destino;
import jakarta.jms.DeliveryMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.JMSException;
import jakarta.jms.Session;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "passly.mensajeria.publicador-activo", havingValue = "true", matchIfMissing = true)
class DespachadorDeEventos {
    private static final Logger log = LoggerFactory.getLogger(DespachadorDeEventos.class);
    private final JdbcClient jdbc;
    private final ConnectionFactory jms;
    private final TransactionTemplate transaccion;

    DespachadorDeEventos(JdbcClient jdbc, ConnectionFactory jms, PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.jms = jms;
        this.transaccion = new TransactionTemplate(manager);
    }

    @Scheduled(fixedDelayString = "${passly.mensajeria.intervalo-ms:2000}")
    public void despachar() {
        for (int procesados = 0; procesados < 32; procesados++) {
            if (!Boolean.TRUE.equals(transaccion.execute(status -> publicarSiguiente()))) {
                return;
            }
        }
    }

    private boolean publicarSiguiente() {
        var pendiente = jdbc.sql("""
                SELECT id, destino, cuerpo, intentos FROM mensajeria.outbox
                WHERE publicado_en IS NULL AND proximo_intento <= CURRENT_TIMESTAMP
                ORDER BY proximo_intento, id LIMIT 1 FOR UPDATE SKIP LOCKED
                """).query((rs, n) -> new Pendiente(rs.getLong("id"),
                        Destino.valueOf(rs.getString("destino")), rs.getString("cuerpo"), rs.getInt("intentos")))
                .optional();
        if (pendiente.isEmpty()) {
            return false;
        }
        Pendiente evento = pendiente.get();
        // El commit JMS precede al commit de PostgreSQL. Si el proceso cae entre ambos,
        // el mensaje se vuelve a publicar y los consumidores descartan el duplicado.
        try (var conexion = jms.createConnection();
                var sesion = conexion.createSession(Session.SESSION_TRANSACTED)) {
            var destino = evento.destino.topico()
                    ? sesion.createTopic(evento.destino.direccion())
                    : sesion.createQueue(evento.destino.direccion());
            try (var productor = sesion.createProducer(destino)) {
                var mensaje = sesion.createTextMessage(evento.cuerpo);
                mensaje.setLongProperty("passlyEventoId", evento.id);
                productor.send(mensaje, DeliveryMode.PERSISTENT, 4, 0);
            }
            sesion.commit();
        } catch (JMSException e) {
            long demora = Math.min(60, 2L << Math.min(evento.intentos, 5));
            jdbc.sql("""
                    UPDATE mensajeria.outbox
                    SET intentos = intentos + 1, proximo_intento = CURRENT_TIMESTAMP + :demora * interval '1 second'
                    WHERE id = :id
                    """).param("demora", demora).param("id", evento.id).update();
            log.warn("Se reintentará publicar el evento {} en {} en {} s: {}", evento.id,
                    evento.destino.direccion(), demora, e.getClass().getSimpleName());
            return true;
        }
        jdbc.sql("""
                UPDATE mensajeria.outbox SET publicado_en = CURRENT_TIMESTAMP, cuerpo = ''
                WHERE id = :id
                """).param("id", evento.id).update();
        return true;
    }

    private record Pendiente(long id, Destino destino, String cuerpo, int intentos) {}
}
