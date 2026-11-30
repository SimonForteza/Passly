package com.passly.notificaciones.internal;

import com.passly.tickets.TicketEmitido;
import com.passly.tickets.TicketService;
import com.passly.usuarios.UsuarioService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Component
class CorreoDeEntradas {
    private final CorreoRepository correos;
    private final TicketService tickets;
    private final UsuarioService usuarios;
    private final JdbcClient jdbc;
    private final JsonMapper mapper;

    CorreoDeEntradas(CorreoRepository correos, TicketService tickets, UsuarioService usuarios,
            JdbcClient jdbc, JsonMapper mapper) {
        this.correos = correos;
        this.tickets = tickets;
        this.usuarios = usuarios;
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Transactional
    @JmsListener(id = "notificaciones-ticket-emitido", destination = "ticket.emitido::notificaciones.ticket.emitido",
            containerFactory = "suscripcionesDeTickets")
    public void recibir(String json) {
        var emision = mapper.readValue(json, TicketEmitido.class);
        if (emision.idComprador() == null) {
            return; // La entrega al invitado sigue el flujo del enlace privado.
        }
        int registrada = jdbc.sql("""
                INSERT INTO notificaciones.entrega_orden (id_orden) VALUES (:orden)
                ON CONFLICT (id_orden) DO NOTHING
                """).param("orden", emision.idOrden()).update();
        if (registrada == 0) {
            return;
        }

        var comprador = usuarios.consultarUsuario(emision.idComprador());
        var entradas = tickets.listarTicketsDeOrden(emision.idOrden(), emision.idComprador());
        if (entradas.isEmpty()) {
            throw new IllegalStateException("Sin entradas para la orden " + emision.idOrden());
        }
        // DEF-012: el evento por su nombre, fecha y lugar, no por su numero interno. La descripcion
        // viaja en el mensaje (Notificaciones no consulta a Eventos). Un mensaje viejo sin ella
        // muestra solo el tipo de entrada.
        Map<Long, String> eventoPorTicket = new HashMap<>();
        for (var entrada : emision.entradas()) {
            if (entrada.evento() != null) {
                eventoPorTicket.put(entrada.idTicket(), entrada.evento());
            }
        }
        String detalle = IntStream.range(0, entradas.size())
                .mapToObj(i -> {
                    var entrada = entradas.get(i);
                    String evento = eventoPorTicket.get(entrada.id());
                    return (i + 1) + ". " + (evento == null ? "" : evento + " · ")
                            + entrada.nombreTipoEntrada() + " (entrada N.º " + entrada.id() + ")";
                })
                .collect(Collectors.joining("\n"));
        var correo = new Correo(comprador.email(), "Tus entradas de Passly · orden " + emision.idOrden(),
                "Tu compra fue confirmada. Adjuntamos los QR que podés mostrar al ingresar.\n\n" + detalle);
        for (var entrada : entradas) {
            correo.adjuntar("entrada-" + entrada.id() + ".png", "image/png", entrada.qrBase64());
        }
        correos.save(correo);
    }
}
