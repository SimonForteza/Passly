package com.passly.ventas.internal.negocio;

import com.passly.eventos.EventoCancelado;
import com.passly.notificaciones.CorreoService;
import com.passly.usuarios.UsuarioService;
import com.passly.usuarios.dto.UsuarioDTO;
import com.passly.ventas.internal.datos.Orden;
import com.passly.ventas.internal.datos.OrdenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * HU-14 (PAS-54): cuando se cancela un evento, avisa por correo a cada comprador que tiene
 * ordenes de ese evento, con cuenta o como invitado.
 *
 * <p><b>Por que un evento de dominio y no una llamada.</b> Eventos no puede depender de Ventas:
 * Ventas ya depende de Eventos y se formaria un ciclo. Eventos publica {@link EventoCancelado} y
 * este listener lo escucha.
 *
 * <p><b>Sincronico, en la transaccion de la cancelacion.</b> Solo encola: inserta filas en la cola
 * de {@code notificaciones}, sin tocar la red. El envio real lo hace {@code DespachadorDeCorreo}
 * despues, con sus reintentos. Asi, o el evento queda cancelado con todos los avisos encolados, o
 * no pasa ninguna de las dos cosas: no hay compradores que se queden sin enterarse.
 *
 * <p>Un mail por comprador, no por orden: quien compro dos veces recibe un solo aviso con sus
 * ordenes. El email sale de la cuenta del usuario, o del que se guardo en la orden del invitado.
 *
 * <p><b>Fuera de alcance:</b> los reintegros. El correo lo dice y deriva a la productora.
 */
@Component
class AvisoDeCancelacion {

    private static final Logger log = LoggerFactory.getLogger(AvisoDeCancelacion.class);
    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'a las' HH:mm", Locale.forLanguageTag("es-AR"));
    private static final ZoneId ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    private final OrdenRepository ordenes;
    private final UsuarioService usuarios;
    private final CorreoService correos;

    AvisoDeCancelacion(OrdenRepository ordenes, UsuarioService usuarios, CorreoService correos) {
        this.ordenes = ordenes;
        this.usuarios = usuarios;
        this.correos = correos;
    }

    @EventListener
    void alCancelarseUnEvento(EventoCancelado evento) {
        Map<String, Destinatario> porEmail = new LinkedHashMap<>();
        for (Orden orden : ordenes.findConItemsDelEvento(evento.idEvento())) {
            Destinatario comprador = comprador(orden);
            porEmail.computeIfAbsent(comprador.email().trim().toLowerCase(Locale.ROOT),
                    email -> new Destinatario(comprador.email().trim(), comprador.nombre()))
                    .ordenes().add(orden.getId());
        }

        porEmail.values().forEach(destinatario ->
                correos.encolar(destinatario.email(), "Se canceló " + evento.nombre(), cuerpo(evento, destinatario)));
        // Sin emails: alcanza con cuantos.
        log.info("Evento {} cancelado: {} aviso(s) encolado(s)", evento.idEvento(), porEmail.size());
    }

    private Destinatario comprador(Orden orden) {
        if (orden.getCompradorId() == null) {
            return new Destinatario(orden.getCompradorEmail(), orden.getCompradorNombre());
        }
        UsuarioDTO usuario = usuarios.consultarUsuario(orden.getCompradorId());
        return new Destinatario(usuario.email(), usuario.nombre());
    }

    private static String cuerpo(EventoCancelado evento, Destinatario destinatario) {
        String saludo = destinatario.nombre() == null || destinatario.nombre().isBlank()
                ? "Hola," : "Hola, " + destinatario.nombre() + ":";
        String ordenesDelComprador = destinatario.ordenes().size() == 1
                ? "tu orden N.º " + destinatario.ordenes().getFirst()
                : "tus órdenes N.º " + String.join(", ", destinatario.ordenes().stream().map(String::valueOf).toList());
        return saludo + "\n\n"
                + "La productora canceló " + evento.nombre() + ", que era el "
                + FECHA.format(evento.fechaHora().atZoneSameInstant(ARGENTINA)) + " en " + evento.lugar() + ".\n\n"
                + "El evento no se va a realizar. Te escribimos por " + ordenesDelComprador + ".\n\n"
                + "Passly no gestiona los reintegros: para eso, comunicate con la productora del evento.\n\n"
                + "Passly";
    }

    private record Destinatario(String email, String nombre, List<Long> ordenes) {
        Destinatario(String email, String nombre) {
            this(email, nombre, new ArrayList<>());
        }
    }
}
