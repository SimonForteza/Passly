package com.passly.accesos.internal.negocio;

import com.passly.tickets.TicketEmitido;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import java.util.Optional;

@Component
class PrecargaDeTickets {
    private final JdbcClient jdbc;
    private final JsonMapper mapper;

    PrecargaDeTickets(JdbcClient jdbc, JsonMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @JmsListener(id = "accesos-ticket-emitido", destination = "ticket.emitido::accesos.ticket.emitido",
            containerFactory = "suscripcionesDeTickets")
    @Transactional
    public void recibir(String json) {
        TicketEmitido emision = mapper.readValue(json, TicketEmitido.class);
        for (var entrada : emision.entradas()) {
            jdbc.sql("""
                    INSERT INTO accesos.ticket_precargado (id_ticket, id_evento, huella_qr)
                    VALUES (:ticket, :evento, :huella) ON CONFLICT (id_ticket) DO NOTHING
                    """).param("ticket", entrada.idTicket()).param("evento", entrada.idEvento())
                    .param("huella", entrada.huellaQr()).update();
        }
    }

    Optional<Long> buscarTicketDeOtroEvento(String contenidoQr, Long idEvento) {
        return jdbc.sql("""
                SELECT id_ticket FROM accesos.ticket_precargado
                WHERE huella_qr = :huella AND id_evento <> :evento
                """).param("huella", TicketEmitido.huella(contenidoQr)).param("evento", idEvento)
                .query(Long.class).optional();
    }
}
