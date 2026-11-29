package com.passly.eventos.internal.negocio;

import com.passly.eventos.CupoInsuficienteException;
import com.passly.eventos.EstadoEvento;
import com.passly.eventos.EventoNoEncontradoException;
import com.passly.eventos.PortadaNoEncontradaException;
import com.passly.eventos.ProductoraNoGestionableException;
import com.passly.eventos.TipoEntradaNoEncontradoException;
import com.passly.eventos.dto.AmpliarCupoRequest;
import com.passly.eventos.dto.CrearEventoRequest;
import com.passly.eventos.dto.CrearTipoEntradaRequest;
import com.passly.eventos.dto.DescontarCupoRequest;
import com.passly.eventos.dto.DisponibilidadDTO;
import com.passly.eventos.dto.EditarEventoRequest;
import com.passly.eventos.dto.EditarTipoEntradaRequest;
import com.passly.eventos.dto.EventoDTO;
import com.passly.eventos.dto.PortadaDTO;
import com.passly.eventos.internal.datos.Evento;
import com.passly.eventos.internal.datos.EventoRepository;
import com.passly.eventos.internal.datos.Portada;
import com.passly.eventos.internal.datos.PortadaRepository;
import com.passly.eventos.internal.datos.TipoEntrada;
import com.passly.eventos.internal.datos.TipoEntradaRepository;
import com.passly.productoras.ProductoraService;
import com.passly.productoras.dto.ProductoraDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import com.passly.eventos.EventoCancelado;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Reglas de {@link EventoServiceImpl} sin Spring ni base (PAS-49): quien puede gestionar, que ve
 * el publico de un borrador, el orden del descuento de cupo y la portada.
 *
 * <p>Hasta ahora este servicio solo lo cubrian los tests de integracion por HTTP. PIT (mutation
 * testing, contra los unitarios) lo marcaba entero como "sin cobertura": cualquier cambio a una de
 * estas reglas solo se detectaba levantando el contexto y la base. Los repositorios y
 * {@link ProductoraService} son mocks; el {@link EventoMapper} es el real.
 */
class EventoServiceImplTest {

    private static final long PRODUCTORA = 1L;
    private static final long OTRA_PRODUCTORA = 2L;
    private static final long DUENIO = 7L;
    private static final long AJENO = 8L;
    private static final long ID_EVENTO = 100L;
    private static final long ID_GENERAL = 10L;
    private static final OffsetDateTime FECHA = OffsetDateTime.of(2027, 3, 20, 22, 0, 0, 0, ZoneOffset.UTC);
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00, 0x01};

    private final EventoRepository eventos = mock(EventoRepository.class);
    private final TipoEntradaRepository tipos = mock(TipoEntradaRepository.class);
    private final PortadaRepository portadas = mock(PortadaRepository.class);
    private final ProductoraService productoras = mock(ProductoraService.class);
    private final ApplicationEventPublisher publicador = mock(ApplicationEventPublisher.class);
    private final EventoServiceImpl servicio =
            new EventoServiceImpl(eventos, tipos, portadas, productoras, new EventoMapper(), publicador);

    @BeforeEach
    void productorasConocidas() {
        when(productoras.puedeGestionarEventos(PRODUCTORA, DUENIO)).thenReturn(true);
        when(productoras.consultarProductora(PRODUCTORA)).thenReturn(productora(PRODUCTORA, "Aurora"));
        when(productoras.consultarProductora(OTRA_PRODUCTORA)).thenReturn(productora(OTRA_PRODUCTORA, "Nocturna"));
        when(productoras.listarProductoras()).thenReturn(List.of(
                productora(PRODUCTORA, "Aurora"), productora(OTRA_PRODUCTORA, "Nocturna")));
    }

    // --- Crear ---------------------------------------------------------------------------------

    @Test
    void crearEventoLoGuardaEnBorradorConSusTiposYElOrganizador() {
        when(eventos.save(any(Evento.class))).thenAnswer(inv -> conId(inv.getArgument(0), ID_EVENTO));
        CrearEventoRequest solicitud = new CrearEventoRequest(PRODUCTORA, "Jazz", "Al aire libre", FECHA, "Parque",
                List.of(new CrearTipoEntradaRequest("General", new BigDecimal("1000.00"), 50),
                        new CrearTipoEntradaRequest("VIP", new BigDecimal("5000.00"), 10)));

        EventoDTO dto = servicio.crearEvento(solicitud, DUENIO);

        assertThat(dto.id()).isEqualTo(ID_EVENTO);
        assertThat(dto.estado()).isEqualTo(EstadoEvento.BORRADOR);
        assertThat(dto.nombre()).isEqualTo("Jazz");
        assertThat(dto.organizador().nombreComercial()).isEqualTo("Aurora");
        assertThat(dto.tiposEntrada()).extracting("nombre").containsExactly("General", "VIP");
        assertThat(dto.tiposEntrada()).extracting("cupoDisponible").containsExactly(50, 10);
    }

    @Test
    void crearEventoParaUnaProductoraQueNoGestionaLanza403YNoGuarda() {
        CrearEventoRequest solicitud = new CrearEventoRequest(PRODUCTORA, "Jazz", null, FECHA, "Parque", List.of());

        assertThatThrownBy(() -> servicio.crearEvento(solicitud, AJENO))
                .isInstanceOf(ProductoraNoGestionableException.class);
        verify(eventos, never()).save(any());
    }

    // --- Consultar: el borrador es invisible para quien no lo gestiona --------------------------

    @Test
    void elPublicoNoVeUnBorradorPeroSiUnPublicado() {
        Evento borrador = evento();
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(borrador));
        assertThatThrownBy(() -> servicio.consultarEventoPublico(ID_EVENTO))
                .isInstanceOf(EventoNoEncontradoException.class);

        borrador.publicar();
        assertThat(servicio.consultarEventoPublico(ID_EVENTO).estado()).isEqualTo(EstadoEvento.PUBLICADO);
    }

    @Test
    void unBorradorLoVeQuienLoGestionaYParaElRestoNoExiste() {
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(evento()));

        assertThat(servicio.consultarEvento(ID_EVENTO, DUENIO).id()).isEqualTo(ID_EVENTO);
        assertThatThrownBy(() -> servicio.consultarEvento(ID_EVENTO, AJENO))
                .isInstanceOf(EventoNoEncontradoException.class);
    }

    @Test
    void unEventoPublicadoLoVeCualquiera() {
        Evento publicado = evento();
        publicado.publicar();
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(publicado));

        assertThat(servicio.consultarEvento(ID_EVENTO, AJENO).estado()).isEqualTo(EstadoEvento.PUBLICADO);
    }

    @Test
    void consultarUnEventoInexistenteLanza404() {
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.consultarEvento(ID_EVENTO, DUENIO))
                .isInstanceOf(EventoNoEncontradoException.class);
    }

    // --- Transiciones y ediciones: solo quien gestiona la productora ----------------------------

    @Test
    void publicarYCancelarCambianElEstadoSiGestionaLaProductora() {
        Evento evento = evento();
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(evento));

        assertThat(servicio.publicarEvento(ID_EVENTO, DUENIO).estado()).isEqualTo(EstadoEvento.PUBLICADO);
        assertThat(servicio.cancelarEvento(ID_EVENTO, DUENIO).estado()).isEqualTo(EstadoEvento.CANCELADO);
    }

    @Test
    void cancelarPublicaEventoCanceladoParaQueVentasAviseALosCompradores() {
        Evento evento = evento();
        evento.publicar();
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(evento));

        servicio.cancelarEvento(ID_EVENTO, DUENIO);

        ArgumentCaptor<EventoCancelado> publicado = ArgumentCaptor.forClass(EventoCancelado.class);
        verify(publicador).publishEvent(publicado.capture());
        assertThat(publicado.getValue().nombre()).isEqualTo(evento.getNombre());
        assertThat(publicado.getValue().fechaHora()).isEqualTo(evento.getFechaHora());
        assertThat(publicado.getValue().lugar()).isEqualTo(evento.getLugar());
    }

    @Test
    void unaCancelacionRechazadaNoAvisaANadie() {
        Evento evento = evento();
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(evento));

        assertThatThrownBy(() -> servicio.cancelarEvento(ID_EVENTO, AJENO))
                .isInstanceOf(ProductoraNoGestionableException.class);
        verify(publicador, never()).publishEvent(any(Object.class));
    }

    @Test
    void quienNoGestionaLaProductoraNoPuedeOperarSobreElEventoYElEventoNoCambia() {
        Evento evento = evento();
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(evento));

        assertThatThrownBy(() -> servicio.publicarEvento(ID_EVENTO, AJENO))
                .isInstanceOf(ProductoraNoGestionableException.class);
        assertThatThrownBy(() -> servicio.cancelarEvento(ID_EVENTO, AJENO))
                .isInstanceOf(ProductoraNoGestionableException.class);
        assertThatThrownBy(() -> servicio.editarEvento(ID_EVENTO,
                new EditarEventoRequest("Otro", null, FECHA, "Otro"), AJENO))
                .isInstanceOf(ProductoraNoGestionableException.class);
        assertThatThrownBy(() -> servicio.agregarTipoEntrada(ID_EVENTO,
                new CrearTipoEntradaRequest("VIP", BigDecimal.TEN, 1), AJENO))
                .isInstanceOf(ProductoraNoGestionableException.class);
        assertThatThrownBy(() -> servicio.editarTipoEntrada(ID_EVENTO, ID_GENERAL,
                new EditarTipoEntradaRequest("General", BigDecimal.TEN, 1), AJENO))
                .isInstanceOf(ProductoraNoGestionableException.class);
        assertThatThrownBy(() -> servicio.ampliarCupo(ID_EVENTO, ID_GENERAL, new AmpliarCupoRequest(5), AJENO))
                .isInstanceOf(ProductoraNoGestionableException.class);
        assertThatThrownBy(() -> servicio.cambiarPortada(ID_EVENTO, JPEG, AJENO))
                .isInstanceOf(ProductoraNoGestionableException.class);
        assertThatThrownBy(() -> servicio.quitarPortada(ID_EVENTO, AJENO))
                .isInstanceOf(ProductoraNoGestionableException.class);

        assertThat(evento.getEstado()).isEqualTo(EstadoEvento.BORRADOR);
        assertThat(evento.getNombre()).isEqualTo("Jazz");
        assertThat(evento.getTiposEntrada()).hasSize(1);
        assertThat(evento.getTiposEntrada().get(0).getCupoTotal()).isEqualTo(5);
        verify(portadas, never()).save(any());
    }

    @Test
    void lasEdicionesDeQuienGestionaSeAplicanAlEvento() {
        Evento evento = evento();
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(evento));

        servicio.editarEvento(ID_EVENTO, new EditarEventoRequest("Jazz II", "Segunda", FECHA, "Club"), DUENIO);
        servicio.editarTipoEntrada(ID_EVENTO, ID_GENERAL,
                new EditarTipoEntradaRequest("Campo", new BigDecimal("1200.00"), 8), DUENIO);
        servicio.ampliarCupo(ID_EVENTO, ID_GENERAL, new AmpliarCupoRequest(2), DUENIO);
        EventoDTO dto = servicio.agregarTipoEntrada(ID_EVENTO,
                new CrearTipoEntradaRequest("VIP", new BigDecimal("5000.00"), 3), DUENIO);

        assertThat(dto.nombre()).isEqualTo("Jazz II");
        assertThat(dto.lugar()).isEqualTo("Club");
        assertThat(dto.tiposEntrada()).extracting("nombre").containsExactly("Campo", "VIP");
        assertThat(dto.tiposEntrada()).extracting("cupoTotal").containsExactly(10, 3);
        // El flush hace que el tipo de entrada nuevo tenga id en la misma respuesta (bug de PAS-19).
        // Desde PAS-52 tambien hay uno antes de cada respuesta, para que el ETag salga actualizado.
        verify(eventos, org.mockito.Mockito.atLeastOnce()).flush();
    }

    // --- Listados ------------------------------------------------------------------------------

    @Test
    void laCarteleraResuelveElOrganizadorDeCadaEvento() {
        Evento deAurora = evento();
        Evento deNocturna = conId(new Evento(OTRA_PRODUCTORA, "Techno", null, FECHA, "Galpon"), 101L);
        when(eventos.findByEstadoOrderByFechaHoraAsc(EstadoEvento.PUBLICADO)).thenReturn(List.of(deAurora, deNocturna));

        List<EventoDTO> cartelera = servicio.listarEventosPublicados();

        assertThat(cartelera).extracting(d -> d.organizador().nombreComercial()).containsExactly("Aurora", "Nocturna");
    }

    @Test
    void losPublicadosDeUnaProductoraSalenDelRepositorioFiltrados() {
        when(eventos.findByEstadoAndProductoraIdOrderByFechaHoraAsc(EstadoEvento.PUBLICADO, PRODUCTORA))
                .thenReturn(List.of(evento()));

        assertThat(servicio.listarEventosPublicadosDeProductora(PRODUCTORA)).extracting(EventoDTO::id)
                .containsExactly(ID_EVENTO);
    }

    @Test
    void elBackofficeListaTodoSoloAQuienGestionaLaProductora() {
        when(eventos.findByProductoraIdOrderByFechaHoraAsc(PRODUCTORA)).thenReturn(List.of(evento()));

        assertThat(servicio.listarEventosDeProductora(PRODUCTORA, DUENIO)).hasSize(1);
        assertThatThrownBy(() -> servicio.listarEventosDeProductora(PRODUCTORA, AJENO))
                .isInstanceOf(ProductoraNoGestionableException.class);
    }

    // --- Disponibilidad y descuento de cupo -----------------------------------------------------

    @Test
    void hayDisponibilidadSoloSiQuedaCupoYElEventoEstaPublicado() {
        Evento evento = evento();
        TipoEntrada general = evento.getTiposEntrada().get(0);
        when(tipos.findById(ID_GENERAL)).thenReturn(Optional.of(general));

        DisponibilidadDTO enBorrador = servicio.consultarDisponibilidad(ID_GENERAL);
        assertThat(enBorrador.hayDisponibilidad()).isFalse();
        assertThat(enBorrador.cupoDisponible()).isEqualTo(5);
        assertThat(enBorrador.idEvento()).isEqualTo(ID_EVENTO);
        assertThat(enBorrador.precio()).isEqualByComparingTo("1000.00");

        evento.publicar();
        assertThat(servicio.consultarDisponibilidad(ID_GENERAL).hayDisponibilidad()).isTrue();

        evento.descontarCupo(ID_GENERAL, 5);
        assertThat(servicio.consultarDisponibilidad(ID_GENERAL).hayDisponibilidad()).isFalse();
    }

    @Test
    void consultarDisponibilidadDeUnTipoInexistenteLanza404() {
        when(tipos.findById(ID_GENERAL)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.consultarDisponibilidad(ID_GENERAL))
                .isInstanceOf(TipoEntradaNoEncontradoException.class);
    }

    @Test
    void descontarCupoRecorreLasLineasOrdenadasPorIdYHaceFlushDeCadaUna() {
        Evento evento = eventoConDosTipos();
        when(eventos.findByTipoEntradaId(any())).thenReturn(Optional.of(evento));

        // Llegan desordenadas: se descuentan por id ascendente, para que dos compras
        // concurrentes tomen los locks en el mismo orden (menos ventana de deadlock).
        servicio.descontarCupo(List.of(new DescontarCupoRequest(20L, 2), new DescontarCupoRequest(ID_GENERAL, 1)));

        InOrder orden = inOrder(eventos);
        orden.verify(eventos).findByTipoEntradaId(ID_GENERAL);
        orden.verify(eventos).flush();
        orden.verify(eventos).findByTipoEntradaId(20L);
        orden.verify(eventos).flush();
        assertThat(evento.getTiposEntrada()).extracting(TipoEntrada::getCupoDisponible).containsExactly(4, 8);
    }

    @Test
    void descontarCupoDeUnTipoInexistenteLanza404() {
        when(eventos.findByTipoEntradaId(ID_GENERAL)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio.descontarCupo(List.of(new DescontarCupoRequest(ID_GENERAL, 1))))
                .isInstanceOf(TipoEntradaNoEncontradoException.class);
    }

    @Test
    void descontarCupoDeUnBorradorLanzaCupoInsuficiente() {
        when(eventos.findByTipoEntradaId(ID_GENERAL)).thenReturn(Optional.of(evento()));
        assertThatThrownBy(() -> servicio.descontarCupo(List.of(new DescontarCupoRequest(ID_GENERAL, 1))))
                .isInstanceOf(CupoInsuficienteException.class);
    }

    // --- Portada -------------------------------------------------------------------------------

    @Test
    void cambiarLaPortadaGuardaElArchivoConSuTipoYLaMarcaEnElEvento() {
        Evento evento = evento();
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(evento));
        when(portadas.findById(ID_EVENTO)).thenReturn(Optional.empty());

        EventoDTO dto = servicio.cambiarPortada(ID_EVENTO, JPEG, DUENIO);

        ArgumentCaptor<Portada> guardada = ArgumentCaptor.forClass(Portada.class);
        verify(portadas).save(guardada.capture());
        assertThat(guardada.getValue().getEventoId()).isEqualTo(ID_EVENTO);
        assertThat(guardada.getValue().getContenido()).isEqualTo(JPEG);
        assertThat(guardada.getValue().getTipoContenido()).isEqualTo("image/jpeg");
        assertThat(guardada.getValue().getActualizadaEn()).isEqualTo(evento.getPortadaActualizadaEn());
        assertThat(evento.tienePortada()).isTrue();
        assertThat(dto.portadaUrl()).startsWith("/api/eventos/" + ID_EVENTO + "/portada?v=");
    }

    @Test
    void quitarLaPortadaLaBorraYElEventoQuedaSinPortada() {
        Evento evento = evento();
        evento.cambiarPortada(FECHA);
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(evento));

        EventoDTO dto = servicio.quitarPortada(ID_EVENTO, DUENIO);

        verify(portadas).deleteById(ID_EVENTO);
        assertThat(evento.tienePortada()).isFalse();
        assertThat(dto.portadaUrl()).isNull();
    }

    @Test
    void laPortadaDeUnBorradorSoloLaVeQuienLoGestiona() {
        Evento evento = evento();
        evento.cambiarPortada(FECHA);
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(evento));
        when(portadas.findById(ID_EVENTO)).thenReturn(Optional.of(new Portada(ID_EVENTO, JPEG, "image/jpeg", FECHA)));

        assertThatThrownBy(() -> servicio.obtenerPortadaPublica(ID_EVENTO))
                .isInstanceOf(EventoNoEncontradoException.class);
        assertThatThrownBy(() -> servicio.obtenerPortada(ID_EVENTO, AJENO))
                .isInstanceOf(EventoNoEncontradoException.class);

        PortadaDTO paraElDuenio = servicio.obtenerPortada(ID_EVENTO, DUENIO);
        assertThat(paraElDuenio.contenido()).isEqualTo(JPEG);
        assertThat(paraElDuenio.tipoContenido()).isEqualTo("image/jpeg");
        assertThat(paraElDuenio.version()).isEqualTo(FECHA.toInstant().toEpochMilli());
        assertThat(paraElDuenio.publica()).as("un borrador no es cacheable como publico").isFalse();
    }

    @Test
    void laPortadaDeUnPublicadoEsPublica() {
        Evento evento = evento();
        evento.cambiarPortada(FECHA);
        evento.publicar();
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(evento));
        when(portadas.findById(ID_EVENTO)).thenReturn(Optional.of(new Portada(ID_EVENTO, JPEG, "image/jpeg", FECHA)));

        assertThat(servicio.obtenerPortadaPublica(ID_EVENTO).publica()).isTrue();
    }

    @Test
    void unEventoSinPortadaResponde404AunqueSeaPublico() {
        Evento evento = evento();
        evento.publicar();
        when(eventos.findById(ID_EVENTO)).thenReturn(Optional.of(evento));

        assertThatThrownBy(() -> servicio.obtenerPortadaPublica(ID_EVENTO))
                .isInstanceOf(PortadaNoEncontradaException.class);
    }

    // --- Armado ----------------------------------------------------------------------------------

    /** Borrador de Aurora (id 100) con un tipo General de 5 lugares (id 10). */
    private static Evento evento() {
        Evento evento = conId(new Evento(PRODUCTORA, "Jazz", "desc", FECHA, "Parque"), ID_EVENTO);
        TipoEntrada general = new TipoEntrada("General", new BigDecimal("1000.00"), 5);
        ReflectionTestUtils.setField(general, "id", ID_GENERAL);
        evento.agregarTipoEntrada(general);
        return evento;
    }

    /** Publicado, con General (5 lugares, id 10) y VIP (10 lugares, id 20). */
    private static Evento eventoConDosTipos() {
        Evento evento = evento();
        TipoEntrada vip = new TipoEntrada("VIP", new BigDecimal("5000.00"), 10);
        ReflectionTestUtils.setField(vip, "id", 20L);
        evento.agregarTipoEntrada(vip);
        evento.publicar();
        return evento;
    }

    private static Evento conId(Evento evento, long id) {
        ReflectionTestUtils.setField(evento, "id", id);
        return evento;
    }

    private static ProductoraDTO productora(long id, String nombre) {
        return new ProductoraDTO(id, nombre, "30712345678", null, null);
    }
}
