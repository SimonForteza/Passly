package com.passly.tickets.internal.negocio;

import com.passly.mensajeria.Outbox;
import com.passly.tickets.TicketEmitido;
import com.passly.tickets.dto.EmitirTicketsRequest;
import com.passly.tickets.dto.LineaDeEmisionDTO;
import com.passly.tickets.dto.TicketDTO;
import com.passly.tickets.dto.UsoTicketDTO;
import com.passly.tickets.internal.datos.Ticket;
import com.passly.tickets.internal.datos.TicketRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Reglas de {@link TicketServiceImpl} sin Spring ni base (PAS-49): un ticket con QR firmado por
 * unidad, y los cuatro resultados de validar en la puerta. El {@link GeneradorDeQr} es el real (la
 * firma HMAC es parte de lo que se prueba); el repositorio es un mock, asi que el UPDATE
 * condicional de uso unico se simula con lo que devuelve {@code consumir}. La carrera real entre
 * dos validaciones la cubre {@code AccesosIntegrationTest} contra Postgres.
 */
class TicketServiceImplTest {

    private static final long EVENTO = 1L;

    private final TicketRepository repositorio = mock(TicketRepository.class);
    private final GeneradorDeQr qr = new GeneradorDeQr("secreto-de-prueba-de-al-menos-32-caracteres");
    private final Outbox outbox = mock(Outbox.class);
    private final TicketServiceImpl servicio = new TicketServiceImpl(repositorio, qr, new TicketMapper(qr), outbox);

    @Test
    @SuppressWarnings("unchecked")
    void emiteUnTicketPorUnidadConUnQrFirmadoDistinto() {
        when(repositorio.saveAll(any())).thenAnswer(invocacion -> {
            List<Ticket> nuevos = invocacion.getArgument(0);
            for (int indice = 0; indice < nuevos.size(); indice++) {
                ReflectionTestUtils.setField(nuevos.get(indice), "id", (long) indice + 1);
            }
            return nuevos;
        });
        servicio.emitirTickets(new EmitirTicketsRequest(30L, 4L, List.of(
                new LineaDeEmisionDTO(EVENTO, 10L, "General", 2),
                new LineaDeEmisionDTO(EVENTO, 20L, "VIP", 1))));

        ArgumentCaptor<List<Ticket>> guardados = ArgumentCaptor.forClass(List.class);
        verify(repositorio).saveAll(guardados.capture());
        List<Ticket> tickets = guardados.getValue();
        assertThat(tickets).hasSize(3);
        assertThat(tickets).extracting(Ticket::getNombreTipoEntrada).containsExactly("General", "General", "VIP");
        assertThat(tickets).extracting(Ticket::getTipoEntradaId).containsExactly(10L, 10L, 20L);
        assertThat(tickets).allSatisfy(t -> {
            assertThat(t.getOrdenId()).isEqualTo(30L);
            assertThat(t.getCompradorId()).isEqualTo(4L);
            assertThat(t.getEventoId()).isEqualTo(EVENTO);
            assertThat(qr.esValido(t.getContenidoQr())).isTrue();
        });
        assertThat(tickets).extracting(Ticket::getContenidoQr).doesNotHaveDuplicates();

        var emision = ArgumentCaptor.forClass(TicketEmitido.class);
        verify(outbox).registrar(eq(Outbox.Destino.TICKET_EMITIDO), eq(30L), emision.capture());
        assertThat(emision.getValue().idComprador()).isEqualTo(4L);
        assertThat(emision.getValue().entradas()).extracting(TicketEmitido.Entrada::idTicket)
                .containsExactly(1L, 2L, 3L);
    }

    @Test
    void listarLosTicketsDeUnaOrdenLosDevuelveConSuImagenQr() {
        Ticket ticket = ticket(7L);
        when(repositorio.findByOrdenIdAndCompradorIdOrderByIdAsc(30L, 4L)).thenReturn(List.of(ticket));

        List<TicketDTO> tickets = servicio.listarTicketsDeOrden(30L, 4L);

        assertThat(tickets).hasSize(1);
        assertThat(tickets.get(0).id()).isEqualTo(7L);
        assertThat(tickets.get(0).contenidoQr()).isEqualTo(ticket.getContenidoQr());
    }

    @Test
    void unQrConLaFirmaAdulteradaEsInvalidoYNiSiquieraSeBusca() {
        String adulterado = ticket(7L).getContenidoQr() + "x";

        UsoTicketDTO uso = servicio.validarYUsar(adulterado, EVENTO);

        assertThat(uso.resultado()).isEqualTo(UsoTicketDTO.Resultado.INVALIDO);
        assertThat(servicio.esContenidoQrValido(adulterado)).isFalse();
        verify(repositorio, never()).findByContenidoQr(anyString());
    }

    @Test
    void unQrBienFirmadoQueNoCorrespondeANingunTicketEsInvalido() {
        String contenido = qr.crearContenido(UUID.randomUUID());
        when(repositorio.findByContenidoQr(contenido)).thenReturn(Optional.empty());

        assertThat(servicio.validarYUsar(contenido, EVENTO).resultado()).isEqualTo(UsoTicketDTO.Resultado.INVALIDO);
    }

    @Test
    void unTicketDeOtroEventoNoSeConsume() {
        Ticket ticket = ticket(7L);
        when(repositorio.findByContenidoQr(ticket.getContenidoQr())).thenReturn(Optional.of(ticket));

        UsoTicketDTO uso = servicio.validarYUsar(ticket.getContenidoQr(), 99L);

        assertThat(uso.resultado()).isEqualTo(UsoTicketDTO.Resultado.OTRO_EVENTO);
        assertThat(uso.idTicket()).isEqualTo(7L);
        verify(repositorio, never()).consumir(anyString(), anyLong(), any(OffsetDateTime.class));
    }

    @Test
    void elPrimerUsoEsValidoYElSegundoYaUsado() {
        Ticket ticket = ticket(7L);
        String contenido = ticket.getContenidoQr();
        when(repositorio.findByContenidoQr(contenido)).thenReturn(Optional.of(ticket));
        when(repositorio.consumir(anyString(), anyLong(), any(OffsetDateTime.class))).thenReturn(1, 0);

        UsoTicketDTO primero = servicio.validarYUsar(contenido, EVENTO);
        UsoTicketDTO segundo = servicio.validarYUsar(contenido, EVENTO);

        assertThat(primero.resultado()).isEqualTo(UsoTicketDTO.Resultado.VALIDO);
        assertThat(primero.idTicket()).isEqualTo(7L);
        assertThat(primero.idEvento()).isEqualTo(EVENTO);
        assertThat(primero.nombreTipoEntrada()).isEqualTo("General");
        assertThat(segundo.resultado()).isEqualTo(UsoTicketDTO.Resultado.YA_USADO);
    }

    private Ticket ticket(long id) {
        UUID codigo = UUID.randomUUID();
        Ticket ticket = new Ticket(codigo, 30L, 4L, EVENTO, 10L, "General", qr.crearContenido(codigo));
        ReflectionTestUtils.setField(ticket, "id", id);
        return ticket;
    }
}
