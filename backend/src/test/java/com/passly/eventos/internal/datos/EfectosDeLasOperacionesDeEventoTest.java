package com.passly.eventos.internal.datos;

import com.passly.eventos.CupoInsuficienteException;
import com.passly.eventos.EdicionDeEventoInvalidaException;
import com.passly.eventos.TipoEntradaNoEncontradoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Que cada operacion permitida del patron State <b>haga</b> lo que dice, no solo que no falle
 * (PAS-49).
 *
 * <p>{@link MatrizDeEstadosDeEventoTest} prueba que cada estado acepte o rechace cada operacion.
 * PIT (mutation testing) mostro el hueco: si se borraba la linea de {@link Borrador#editarDatos}
 * que aplica los cambios, la matriz seguia en verde, porque "no lanzo excepcion" tambien es lo que
 * pasa cuando no se hace nada. Este test verifica el efecto de cada operacion en cada estado que la
 * admite, y los bordes de cupo (vender exactamente lo que queda, bajar el cupo justo a lo vendido).
 *
 * <p>Unitario puro, igual que la matriz: sin Spring ni base de datos.
 */
class EfectosDeLasOperacionesDeEventoTest {

    private static final long ID_GENERAL = 10L;
    private static final long ID_VIP = 20L;
    private static final OffsetDateTime FECHA = OffsetDateTime.of(2027, 3, 20, 22, 0, 0, 0, ZoneOffset.UTC);

    // --- Editar datos: solo borrador ------------------------------------------------------------

    @Test
    void editarDatosEnBorradorReemplazaNombreDescripcionFechaYLugar() {
        Evento evento = eventoEnBorrador();
        OffsetDateTime nuevaFecha = FECHA.plusDays(7);

        evento.editarDatos("Fiesta de cierre", "Con DJ invitado", nuevaFecha, "Club Norte");

        assertThat(evento.getNombre()).isEqualTo("Fiesta de cierre");
        assertThat(evento.getDescripcion()).isEqualTo("Con DJ invitado");
        assertThat(evento.getFechaHora()).isEqualTo(nuevaFecha);
        assertThat(evento.getLugar()).isEqualTo("Club Norte");
    }

    // --- Agregar tipo de entrada: borrador y publicado -------------------------------------------

    @ParameterizedTest(name = "publicado = {0}")
    @ValueSource(booleans = {false, true})
    void agregarTipoDeEntradaLoSumaConTodoSuCupoLibreYLoAsociaAlEvento(boolean publicado) {
        Evento evento = publicado ? eventoPublicado() : eventoEnBorrador();

        evento.sumarTipoEntrada("Preventa", new BigDecimal("800.00"), 30);

        assertThat(evento.getTiposEntrada()).hasSize(3);
        TipoEntrada nuevo = evento.getTiposEntrada().get(2);
        assertThat(nuevo.getNombre()).isEqualTo("Preventa");
        assertThat(nuevo.getPrecio()).isEqualByComparingTo("800.00");
        assertThat(nuevo.getCupoTotal()).isEqualTo(30);
        assertThat(nuevo.getCupoDisponible()).isEqualTo(30);
        assertThat(nuevo.getEvento()).isSameAs(evento);
    }

    @Test
    void agregarUnTipoDeEntradaConNombreRepetidoSinImportarMayusculasLanza409YNoLoSuma() {
        Evento evento = eventoEnBorrador();

        assertThatThrownBy(() -> evento.sumarTipoEntrada("vip", new BigDecimal("1.00"), 1))
                .isInstanceOf(EdicionDeEventoInvalidaException.class);
        assertThat(evento.getTiposEntrada()).hasSize(2);
    }

    // --- Editar tipo de entrada: solo borrador -------------------------------------------------

    @Test
    void editarUnTipoDeEntradaCambiaSoloEseTipo() {
        Evento evento = eventoEnBorrador();

        evento.editarTipoEntrada(ID_VIP, "VIP Gold", new BigDecimal("6000.00"), 15);

        TipoEntrada vip = tipo(evento, ID_VIP);
        assertThat(vip.getNombre()).isEqualTo("VIP Gold");
        assertThat(vip.getPrecio()).isEqualByComparingTo("6000.00");
        assertThat(vip.getCupoTotal()).isEqualTo(15);
        TipoEntrada general = tipo(evento, ID_GENERAL);
        assertThat(general.getNombre()).isEqualTo("General");
        assertThat(general.getCupoTotal()).isEqualTo(5);
    }

    @Test
    void editarUnTipoDeEntradaConservandoSuPropioNombreEstaPermitido() {
        Evento evento = eventoEnBorrador();

        evento.editarTipoEntrada(ID_VIP, "VIP", new BigDecimal("7000.00"), 10);

        assertThat(tipo(evento, ID_VIP).getPrecio()).isEqualByComparingTo("7000.00");
    }

    @Test
    void editarUnTipoDeEntradaConElNombreDeOtroLanza409YNoCambiaNada() {
        Evento evento = eventoEnBorrador();

        assertThatThrownBy(() -> evento.editarTipoEntrada(ID_VIP, "GENERAL", new BigDecimal("1.00"), 10))
                .isInstanceOf(EdicionDeEventoInvalidaException.class);
        assertThat(tipo(evento, ID_VIP).getNombre()).isEqualTo("VIP");
    }

    @Test
    void editarUnTipoDeEntradaQueNoEsDelEventoLanzaNoEncontradoAunqueElNombreEsteRepetido() {
        Evento evento = eventoEnBorrador();

        // 404 y no 409: primero se busca el tipo de entrada, despues se valida el nombre.
        assertThatThrownBy(() -> evento.editarTipoEntrada(99L, "General", new BigDecimal("1.00"), 10))
                .isInstanceOf(TipoEntradaNoEncontradoException.class);
    }

    // --- Ampliar cupo: borrador y publicado ----------------------------------------------------

    @ParameterizedTest(name = "publicado = {0}")
    @ValueSource(booleans = {false, true})
    void ampliarCupoSumaAlTotalYAlDisponibleDeEseTipo(boolean publicado) {
        Evento evento = publicado ? eventoPublicado() : eventoEnBorrador();

        evento.ampliarCupo(ID_GENERAL, 7);

        TipoEntrada general = tipo(evento, ID_GENERAL);
        assertThat(general.getCupoTotal()).isEqualTo(12);
        assertThat(general.getCupoDisponible()).isEqualTo(12);
        assertThat(tipo(evento, ID_VIP).getCupoTotal()).isEqualTo(10);
    }

    @Test
    void ampliarCupoDeUnTipoQueNoEsDelEventoLanzaNoEncontrado() {
        Evento evento = eventoPublicado();
        assertThatThrownBy(() -> evento.ampliarCupo(99L, 1)).isInstanceOf(TipoEntradaNoEncontradoException.class);
    }

    // --- Portada: borrador y publicado ---------------------------------------------------------

    @ParameterizedTest(name = "publicado = {0}")
    @ValueSource(booleans = {false, true})
    void cambiarYQuitarLaPortadaSeReflejaEnElEvento(boolean publicado) {
        Evento evento = publicado ? eventoPublicado() : eventoEnBorrador();
        assertThat(evento.tienePortada()).isFalse();

        evento.cambiarPortada(FECHA);
        assertThat(evento.tienePortada()).isTrue();
        assertThat(evento.getPortadaActualizadaEn()).isEqualTo(FECHA);

        evento.quitarPortada();
        assertThat(evento.tienePortada()).isFalse();
        assertThat(evento.getPortadaActualizadaEn()).isNull();
    }

    // --- Pertenencia y bordes de cupo ----------------------------------------------------------

    @Test
    void elEventoPerteneceSoloASuProductora() {
        Evento evento = eventoEnBorrador();
        assertThat(evento.getProductoraId()).isEqualTo(1L);
        assertThat(evento.perteneceA(1L)).isTrue();
        assertThat(evento.perteneceA(2L)).isFalse();
    }

    @Test
    void sePuedeVenderExactamenteLoQueQueda() {
        Evento evento = eventoPublicado();

        evento.descontarCupo(ID_GENERAL, 5);

        assertThat(tipo(evento, ID_GENERAL).getCupoDisponible()).isZero();
        assertThatThrownBy(() -> evento.descontarCupo(ID_GENERAL, 1)).isInstanceOf(CupoInsuficienteException.class);
    }

    @Test
    void elCupoTotalSePuedeBajarJustoALoVendido() {
        TipoEntrada tipo = new TipoEntrada("General", new BigDecimal("1000.00"), 5);
        tipo.descontar(3);

        tipo.editar("General", new BigDecimal("1000.00"), 3);

        assertThat(tipo.getCupoTotal()).isEqualTo(3);
        assertThat(tipo.getCupoDisponible()).isZero();
        assertThat(tipo.vendidas()).isEqualTo(3);
    }

    // --- Armado ----------------------------------------------------------------------------------

    /** Borrador futuro con General (5 lugares, id 10) y VIP (10 lugares, id 20). */
    private static Evento eventoEnBorrador() {
        Evento evento = new Evento(1L, "Fiesta", "desc", FECHA, "Lugar");
        evento.agregarTipoEntrada(conId(new TipoEntrada("General", new BigDecimal("1000.00"), 5), ID_GENERAL));
        evento.agregarTipoEntrada(conId(new TipoEntrada("VIP", new BigDecimal("5000.00"), 10), ID_VIP));
        return evento;
    }

    private static Evento eventoPublicado() {
        Evento evento = eventoEnBorrador();
        evento.publicar();
        return evento;
    }

    private static TipoEntrada conId(TipoEntrada tipo, long id) {
        ReflectionTestUtils.setField(tipo, "id", id);
        return tipo;
    }

    private static TipoEntrada tipo(Evento evento, long id) {
        return evento.getTiposEntrada().stream()
                .filter(t -> t.getId() == id)
                .findFirst()
                .orElseThrow();
    }
}
