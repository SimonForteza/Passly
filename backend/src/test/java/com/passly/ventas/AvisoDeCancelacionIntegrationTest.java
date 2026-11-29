package com.passly.ventas;

import com.jayway.jsonpath.JsonPath;
import com.passly.eventos.EventoService;
import com.passly.eventos.dto.CrearEventoRequest;
import com.passly.eventos.dto.CrearTipoEntradaRequest;
import com.passly.eventos.dto.EventoDTO;
import com.passly.productoras.ProductoraService;
import com.passly.productoras.dto.CrearProductoraRequest;
import com.passly.usuarios.Rol;
import com.passly.usuarios.UsuarioService;
import com.passly.usuarios.dto.CrearUsuarioRequest;
import com.passly.usuarios.dto.UsuarioDTO;
import com.passly.ventas.internal.datos.ItemOrden;
import com.passly.ventas.internal.datos.Orden;
import com.passly.ventas.internal.datos.OrdenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HU-14 (PAS-54), de punta a punta: {@code POST /api/eventos/{id}/cancelacion} encola un correo
 * para cada comprador con ordenes del evento, con cuenta o invitado, en la cola de
 * {@code notificaciones}. Se mira la cola, no el SMTP: el estado no se afirma porque el despachador
 * puede pasarlo a ENVIADO o REINTENTO en cualquier momento. Usa el contexto por defecto, el mismo
 * que {@code CancelacionDeEventoTest}, para no levantar otro pool de conexiones.
 */
@SpringBootTest
class AvisoDeCancelacionIntegrationTest {

    private static final String CLAVE = "passly1234";

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UsuarioService usuarioService;
    @Autowired
    private ProductoraService productoraService;
    @Autowired
    private EventoService eventoService;
    @Autowired
    private OrdenRepository ordenes;
    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void cancelarAvisaUnaVezACadaCompradorDelEventoYANadieMas() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UsuarioDTO organizador = usuario("organizador-" + sufijo, Rol.ORGANIZADOR);
        EventoDTO evento = eventoPublicado(organizador, sufijo);
        EventoDTO otroEvento = eventoPublicado(organizador, sufijo + "-otro");

        UsuarioDTO conCuenta = usuario("comprador-" + sufijo, Rol.COMPRADOR);
        String invitado = "invitado-" + sufijo + "@test.passly";
        String deOtroEvento = "otro-" + sufijo + "@test.passly";
        // Dos ordenes del mismo comprador: recibe un solo aviso, con las dos.
        Orden primera = orden(conCuenta.id(), null, evento);
        Orden segunda = orden(conCuenta.id(), null, evento);
        Orden deInvitado = orden(null, invitado, evento);
        orden(null, deOtroEvento, otroEvento);

        mockMvc.perform(post("/api/eventos/{id}/cancelacion", evento.id()).with(conToken(organizador.email())))
                .andExpect(status().isOk());

        List<Map<String, Object>> encolados = jdbc.queryForList(
                "select destinatario, asunto, cuerpo from notificaciones.correo where asunto = ? order by id",
                "Se canceló " + evento.nombre());
        assertThat(encolados).extracting(c -> c.get("destinatario"))
                .containsExactlyInAnyOrder(conCuenta.email(), invitado);
        assertThat(encolados).allSatisfy(c -> {
            assertThat((String) c.get("cuerpo"))
                    .contains(evento.nombre(), "Lugar de Prueba", "reintegros", "productora");
        });
        String alComprador = cuerpoPara(encolados, conCuenta.email());
        assertThat(alComprador).contains("Hola, Comprador de Prueba:")
                .contains(String.valueOf(primera.getId()), String.valueOf(segunda.getId()));
        assertThat(cuerpoPara(encolados, invitado)).contains(String.valueOf(deInvitado.getId()));
        assertThat(jdbc.queryForObject("select count(*) from notificaciones.correo where destinatario = ?",
                Integer.class, deOtroEvento)).isZero();
    }

    @Test
    void unEventoSinVentasSeCancelaSinEncolarNada() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UsuarioDTO organizador = usuario("organizador-" + sufijo, Rol.ORGANIZADOR);
        EventoDTO evento = eventoPublicado(organizador, sufijo);

        mockMvc.perform(post("/api/eventos/{id}/cancelacion", evento.id()).with(conToken(organizador.email())))
                .andExpect(status().isOk());

        assertThat(jdbc.queryForObject("select count(*) from notificaciones.correo where asunto = ?",
                Integer.class, "Se canceló " + evento.nombre())).isZero();
    }

    @Test
    void siLaCancelacionFallaNoSeAvisaANadie() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UsuarioDTO organizador = usuario("organizador-" + sufijo, Rol.ORGANIZADOR);
        EventoDTO evento = eventoPublicado(organizador, sufijo);
        UsuarioDTO comprador = usuario("comprador-" + sufijo, Rol.COMPRADOR);
        orden(comprador.id(), null, evento);
        eventoService.cancelarEvento(evento.id(), organizador.id());

        // Ya cancelado: 409, y el segundo intento no vuelve a avisar.
        mockMvc.perform(post("/api/eventos/{id}/cancelacion", evento.id()).with(conToken(organizador.email())))
                .andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("select count(*) from notificaciones.correo where destinatario = ?",
                Integer.class, comprador.email())).isEqualTo(1);
    }

    private static String cuerpoPara(List<Map<String, Object>> correos, String destinatario) {
        return correos.stream().filter(c -> destinatario.equals(c.get("destinatario")))
                .map(c -> (String) c.get("cuerpo")).findFirst().orElseThrow();
    }

    /** Una orden ya pagada de una entrada del evento, como la deja la confirmacion de la compra. */
    private Orden orden(Long idComprador, String emailInvitado, EventoDTO evento) {
        Orden orden = new Orden(idComprador, new BigDecimal("1000.00"), "pago-" + UUID.randomUUID(), OffsetDateTime.now());
        if (emailInvitado != null) {
            orden.registrarInvitado("Invitado de Prueba", emailInvitado,
                    UUID.randomUUID().toString().replace("-", ""), OffsetDateTime.now().plusDays(30));
        }
        orden.agregarItem(new ItemOrden(evento.tiposEntrada().get(0).id(), evento.id(), "General",
                new BigDecimal("1000.00"), 1));
        return ordenes.save(orden);
    }

    private UsuarioDTO usuario(String prefijo, Rol rol) {
        String nombre = rol == Rol.ORGANIZADOR ? "Organizador de Prueba" : "Comprador de Prueba";
        return usuarioService.registrarUsuario(new CrearUsuarioRequest(prefijo + "@test.passly", nombre, CLAVE, rol));
    }

    private EventoDTO eventoPublicado(UsuarioDTO organizador, String sufijo) {
        Long idProductora = productoraService.crearProductora(
                new CrearProductoraRequest("Productora " + sufijo, null, null, null), organizador.id()).id();
        EventoDTO borrador = eventoService.crearEvento(new CrearEventoRequest(
                idProductora,
                "Evento " + sufijo,
                "Fixture de AvisoDeCancelacionIntegrationTest",
                OffsetDateTime.now().plusMonths(1),
                "Lugar de Prueba",
                List.of(new CrearTipoEntradaRequest("General", new BigDecimal("1000.00"), 10))
        ), organizador.id());
        return eventoService.publicarEvento(borrador.id(), organizador.id());
    }

    private RequestPostProcessor conToken(String email) throws Exception {
        String cuerpo = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + CLAVE + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String token = JsonPath.read(cuerpo, "$.token");
        return request -> {
            request.addHeader("Authorization", "Bearer " + token);
            return request;
        };
    }
}
