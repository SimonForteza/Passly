package com.passly.mensajeria;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
public class Outbox {
    private final JdbcClient jdbc;
    private final JsonMapper mapper;

    Outbox(JdbcClient jdbc, JsonMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public enum Destino {
        ORDEN_PAGADA("orden.pagada", false),
        TICKET_EMITIDO("ticket.emitido", true);

        private final String direccion;
        private final boolean topico;

        Destino(String direccion, boolean topico) {
            this.direccion = direccion;
            this.topico = topico;
        }

        public String direccion() { return direccion; }
        public boolean topico() { return topico; }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(Destino destino, Long idOrden, Object evento) {
        jdbc.sql("""
                INSERT INTO mensajeria.outbox (destino, id_orden, cuerpo) VALUES (:destino, :orden, :cuerpo)
                """)
                .param("destino", destino.name())
                .param("orden", idOrden)
                .param("cuerpo", mapper.writeValueAsString(evento))
                .update();
    }
}
