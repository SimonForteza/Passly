package com.passly.ventas.internal.negocio;

import com.passly.eventos.EventoService;
import com.passly.mensajeria.Outbox;
import com.passly.eventos.dto.DescontarCupoRequest;
import com.passly.tickets.TicketService;
import com.passly.tickets.dto.EmitirTicketsRequest;
import com.passly.tickets.dto.LineaDeEmisionDTO;
import com.passly.ventas.dto.ItemDeCarritoDTO;
import com.passly.ventas.dto.CompradorDeOrdenDTO;
import com.passly.ventas.internal.datos.ItemOrden;
import com.passly.ventas.internal.datos.Orden;
import com.passly.ventas.internal.datos.OrdenRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * El limite transaccional real de "confirmar compra" (CLAUDE.md 4.11): descuento de cupo ->
 * registro de la orden, en una sola transaccion declarativa. Si algo falla, se revierte todo.
 *
 * <p><b>Por que este metodo vive en un bean aparte de {@code VentaServiceImpl}, y no es un
 * detalle de estilo.</b> {@code VentaServiceImpl.confirmarCompra} tiene que cobrar <i>antes</i>
 * de esto (CLAUDE.md 2: un externo lento no puede mantener una fila bloqueada, y el cobro no es
 * rollbackeable). Si esa transaccion viviera en el mismo objeto que hace el cobro,
 * {@code @Transactional} tendria que estar en la clase o en el metodo que hace las dos cosas —
 * y como Spring aplica {@code @Transactional} con un proxy, una llamada interna
 * ({@code this.confirmar(...)} desde el mismo objeto) <b>no pasa por el proxy y la anotacion no
 * se aplica</b>. La unica forma de que el limite transaccional sea real es que sea un salto
 * entre beans: {@code VentaServiceImpl} (sin {@code @Transactional}) llama a este bean (que si
 * lo tiene) despues de cobrar, nunca antes.
 *
 * <p><b>El payoff del ADR "monolito modular" (CLAUDE.md 4.2), demostrado y no solo afirmado:</b>
 * {@code EventoService.descontarCupo} ya es {@code @Transactional} en
 * {@code EventoServiceImpl}. Al llamarlo desde aca con la propagacion por defecto
 * ({@code REQUIRED}), se <b>une</b> a esta misma transaccion — un solo commit para el
 * {@code UPDATE} sobre {@code eventos.tipo_entrada} y los {@code INSERT} sobre
 * {@code ventas.orden}/{@code ventas.item_orden}, en dos esquemas de la misma base fisica. Con
 * una base por componente esto seria una saga con compensacion.
 */
@Component
class ConfirmacionDeCompra {

    private final EventoService eventoService;
    private final OrdenRepository ordenRepository;
    private final TicketService ticketService;
    private final Outbox outbox;

    ConfirmacionDeCompra(
            EventoService eventoService,
            OrdenRepository ordenRepository,
            TicketService ticketService,
            Outbox outbox,
            com.passly.ventas.internal.datos.IntentoCompraRepository intentos,
            com.passly.notificaciones.CorreoService correos,
            @org.springframework.beans.factory.annotation.Value("${passly.web.origen}") String origen
    ) {
        this.eventoService = eventoService;
        this.ordenRepository = ordenRepository;
        this.ticketService = ticketService;
        this.outbox = outbox;
        this.intentos = intentos;
        this.correos = correos;
        this.origen = origen;
    }

    private final com.passly.ventas.internal.datos.IntentoCompraRepository intentos;
    private final com.passly.notificaciones.CorreoService correos;
    private final String origen;

    @Transactional
    Orden confirmarInvitado(String nombre,String email,String token,String clave,
            java.time.OffsetDateTime vence,List<ItemDeCarritoDTO> items,BigDecimal total,
            String comprobante,OffsetDateTime cobrada) {
        Orden orden=confirmarConIdentidadInvitado(nombre,email,token,vence,items,total,comprobante,cobrada);
        var intento=intentos.findById(clave).orElseThrow();
        intento.ordenId=orden.getId(); intento.estado="CONFIRMADO";
        correos.encolar(email,"Tus entradas de Passly · orden "+orden.getId(),
            "Tu compra fue confirmada. Consultá la orden y tus QR en "+origen+"/orden-invitado#"+token+
            "\nNúmero de orden: "+orden.getId()+". Guardá este enlace privado.");
        return orden;
    }

    /**
     * Compra con cuenta. El intento de la Idempotency-Key (PAS-52) queda CONFIRMADO con el id de la
     * orden en esta misma transaccion: o se registran los dos, o ninguno.
     */
    @Transactional
    Orden confirmar(CompradorDeOrdenDTO comprador,String claveIdempotencia,List<ItemDeCarritoDTO> items,BigDecimal total,
            String comprobanteCobro,OffsetDateTime cobradaEn) {
        Orden orden=confirmarInterno(comprador.id(),comprador.nombre(),comprador.email(),null,null,
                items,total,comprobanteCobro,cobradaEn);
        var intento=intentos.findById(claveIdempotencia).orElseThrow();
        intento.ordenId=orden.getId(); intento.estado="CONFIRMADO";
        return orden;
    }

    @Transactional
    private Orden confirmarConIdentidadInvitado(String nombre,String email,String token,
            OffsetDateTime vence,List<ItemDeCarritoDTO> items,BigDecimal total,
            String comprobanteCobro,OffsetDateTime cobradaEn) {
        return confirmarInterno(null,nombre,email,SeguridadEnlaces.hash(token),vence,items,total,comprobanteCobro,cobradaEn);
    }

    private Orden confirmarInterno(Long idComprador,String nombre,String email,String accesoHash,
            OffsetDateTime vence,List<ItemDeCarritoDTO> items,BigDecimal total,
            String comprobanteCobro,OffsetDateTime cobradaEn) {
        eventoService.descontarCupo(items.stream()
                .map(item -> new DescontarCupoRequest(item.idTipoEntrada(), item.cantidad()))
                .toList());

        Orden orden = new Orden(idComprador, total, comprobanteCobro, cobradaEn);
        for (ItemDeCarritoDTO item : items) {
            orden.agregarItem(new ItemOrden(
                    item.idTipoEntrada(), item.idEvento(), item.nombreTipoEntrada(),
                    item.precioUnitario(), item.cantidad()));
        }
        if (idComprador==null) orden.registrarInvitado(nombre,email,accesoHash,vence);
        // El id de la orden forma parte de cada ticket. saveAndFlush fuerza el INSERT antes de
        // emitirlos, pero todo sigue dentro de esta misma transaccion y se revierte en conjunto.
        orden = ordenRepository.saveAndFlush(orden);

        // DEF-012: el mail de entradas muestra el evento por su nombre, fecha y
        // lugar. Notificaciones no puede consultar a Eventos (seria un ciclo), asi que la
        // descripcion viaja con la emision. Una consulta por evento distinto, no por entrada.
        java.util.Map<Long, String> eventos = new java.util.HashMap<>();
        for (ItemDeCarritoDTO item : items) {
            eventos.computeIfAbsent(item.idEvento(), this::describirEvento);
        }
        ticketService.emitirTickets(new EmitirTicketsRequest(
                orden.getId(),
                idComprador,
                items.stream()
                        .map(item -> new LineaDeEmisionDTO(
                                item.idEvento(),
                                item.idTipoEntrada(),
                                item.nombreTipoEntrada(),
                                item.cantidad(),
                                eventos.get(item.idEvento())))
                        .toList()));

        outbox.registrar(Outbox.Destino.ORDEN_PAGADA, orden.getId(),
                new OrdenPagada(orden.getId(), idComprador, total, cobradaEn, nombre, email));
        return orden;
    }

    private static final java.time.format.DateTimeFormatter FECHA = java.time.format.DateTimeFormatter
            .ofPattern("dd/MM/yyyy 'a las' HH:mm", java.util.Locale.forLanguageTag("es-AR"));
    private static final java.time.ZoneId ARGENTINA = java.time.ZoneId.of("America/Argentina/Buenos_Aires");

    /** "Festival de Jazz, 28/01/2027 a las 21:00, Parque Centenario" (mismo formato que AvisoDeCancelacion). */
    private String describirEvento(Long idEvento) {
        var evento = eventoService.consultarEventoPublico(idEvento);
        return evento.nombre() + ", " + FECHA.format(evento.fechaHora().atZoneSameInstant(ARGENTINA))
                + ", " + evento.lugar();
    }
}
