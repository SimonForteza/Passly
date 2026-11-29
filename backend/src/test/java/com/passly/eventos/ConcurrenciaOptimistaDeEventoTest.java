package com.passly.eventos;

import com.passly.eventos.dto.CrearEventoRequest;
import com.passly.eventos.dto.CrearTipoEntradaRequest;
import com.passly.eventos.dto.EventoDTO;
import com.passly.productoras.ProductoraService;
import com.passly.productoras.dto.CrearProductoraRequest;
import com.passly.usuarios.Rol;
import com.passly.usuarios.UsuarioService;
import com.passly.usuarios.dto.CrearUsuarioRequest;
import com.passly.usuarios.dto.UsuarioDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PAS-52: ETag en {@code GET /api/eventos/{id}} e {@code If-Match} en {@code PUT /api/eventos/{id}}.
 * Un PUT con un ETag viejo da <b>412</b> y no pisa el cambio de otro. Pila HTTP completa contra
 * Postgres, mismo patron que {@code ConfirmarCompraTest}.
 */
@SpringBootTest(properties = {
        "passly.facturacion.consumidor-activo=false",
        "passly.mensajeria.publicador-activo=false",
        "passly.mensajeria.consumidores-ticket-activos=false"})
class ConcurrenciaOptimistaDeEventoTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UsuarioService usuarioService;
    @Autowired
    private ProductoraService productoraService;
    @Autowired
    private EventoService eventoService;

    private MockMvc mockMvc;
    private EventoDTO evento;
    private RequestPostProcessor organizador;
    private Long idOrganizador;

    @BeforeEach
    void borradorDeUnOrganizador() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        String sufijo = UUID.randomUUID().toString();
        UsuarioDTO usuario = usuarioService.registrarUsuario(new CrearUsuarioRequest(
                "etag-" + sufijo + "@test.passly", "Organizador ETag", "passly1234", Rol.ORGANIZADOR));
        Long productora = productoraService.crearProductora(
                new CrearProductoraRequest("ETag " + sufijo, null, null, null), usuario.id()).id();
        evento = eventoService.crearEvento(new CrearEventoRequest(productora, "Fiesta ETag", "Original",
                OffsetDateTime.now().plusMonths(2), "Club",
                List.of(new CrearTipoEntradaRequest("General", new BigDecimal("1000.00"), 50))), usuario.id());
        idOrganizador = usuario.id();
        organizador = user(String.valueOf(usuario.id())).roles("ORGANIZADOR");
    }

    @Test
    void elGetDevuelveEtagYConIfNoneMatchIgualResponde304() throws Exception {
        String etag = mockMvc.perform(get("/api/eventos/{id}", evento.id()).with(organizador))
                .andExpect(status().isOk())
                .andExpect(header().string("ETag", "\"" + evento.revision() + "\""))
                .andExpect(jsonPath("$.revision").value(evento.revision()))
                .andReturn().getResponse().getHeader("ETag");

        mockMvc.perform(get("/api/eventos/{id}", evento.id()).with(organizador).header("If-None-Match", etag))
                .andExpect(status().isNotModified());
    }

    @Test
    void unPutConElEtagVigenteEditaYDevuelveUnEtagNuevo() throws Exception {
        String etag = etagActual();

        String nuevo = mockMvc.perform(editar(etag, "Fiesta editada"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Fiesta editada"))
                .andReturn().getResponse().getHeader("ETag");

        assertThat(nuevo).isNotEqualTo(etag);
        // El ETag de la respuesta del PUT es el vigente: sirve para el siguiente PUT.
        assertThat(etagActual()).isEqualTo(nuevo);
        mockMvc.perform(editar(nuevo, "Fiesta editada dos veces")).andExpect(status().isOk());
    }

    @Test
    void unPutConUnEtagViejoDa412YNoPisaElCambioAjeno() throws Exception {
        String etagDeAna = etagActual();
        String etagDeBeto = etagActual();

        mockMvc.perform(editar(etagDeAna, "Cambio de Ana")).andExpect(status().isOk());

        mockMvc.perform(editar(etagDeBeto, "Cambio de Beto"))
                .andExpect(status().isPreconditionFailed())
                .andExpect(jsonPath("$.status").value(412))
                .andExpect(jsonPath("$.detail").exists());
        assertThat(eventoService.consultarEvento(evento.id(), idOrganizador).nombre()).isEqualTo("Cambio de Ana");
    }

    @Test
    void cambiarUnTipoDeEntradaTambienInvalidaElEtagDelEvento() throws Exception {
        String etag = etagActual();
        eventoService.ampliarCupo(evento.id(), evento.tiposEntrada().getFirst().id(),
                new com.passly.eventos.dto.AmpliarCupoRequest(10), idOrganizador);

        mockMvc.perform(editar(etag, "Con cupo viejo")).andExpect(status().isPreconditionFailed());
    }

    @Test
    void sinIfMatchOConAsteriscoSeEditaIgual() throws Exception {
        mockMvc.perform(put("/api/eventos/{id}", evento.id()).with(organizador)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo("Sin precondicion")))
                .andExpect(status().isOk());
        mockMvc.perform(editar("*", "Con asterisco")).andExpect(status().isOk());
    }

    private String etagActual() throws Exception {
        return mockMvc.perform(get("/api/eventos/{id}", evento.id()).with(organizador))
                .andReturn().getResponse().getHeader("ETag");
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder editar(String ifMatch, String nombre) {
        return put("/api/eventos/{id}", evento.id()).with(organizador)
                .header("If-Match", ifMatch)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo(nombre));
    }

    private String cuerpo(String nombre) {
        return """
                {"nombre":"%s","descripcion":"Original","fechaHora":"%s","lugar":"Club"}
                """.formatted(nombre, evento.fechaHora());
    }
}
