package com.passly.eventos.internal.web;

import com.passly.eventos.EventoService;
import com.passly.eventos.dto.CrearEventoRequest;
import com.passly.eventos.dto.CrearTipoEntradaRequest;
import com.passly.eventos.dto.EventoDTO;
import com.passly.productoras.ProductoraService;
import com.passly.productoras.dto.CrearProductoraRequest;
import com.passly.usuarios.Rol;
import com.passly.usuarios.UsuarioService;
import com.passly.usuarios.dto.CrearUsuarioRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La cartelera publica (HU-01), pedida sin credenciales contra la pila HTTP completa: los
 * borradores no aparecen y el filtro {@code ?productora=} devuelve solo lo de esa productora.
 * Se comparan ids y no cantidades porque la base de test la comparten todas las clases.
 */
@SpringBootTest
class CarteleraTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UsuarioService usuarioService;

    @Autowired
    private ProductoraService productoraService;

    @Autowired
    private EventoService eventoService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void laCarteleraAnonimaMuestraLosPublicadosYNoLosBorradores() throws Exception {
        Productora productora = crearProductora();
        EventoDTO publicado = publicar(crearEvento(productora), productora);
        EventoDTO borrador = crearEvento(productora);

        mockMvc.perform(get("/api/eventos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(publicado.id().intValue())))
                .andExpect(jsonPath("$[*].id", not(hasItem(borrador.id().intValue()))));
    }

    @Test
    void elFiltroPorProductoraDevuelveSoloSusPublicados() throws Exception {
        Productora propia = crearProductora();
        Productora otra = crearProductora();
        EventoDTO publicado = publicar(crearEvento(propia), propia);
        crearEvento(propia);
        publicar(crearEvento(otra), otra);

        mockMvc.perform(get("/api/eventos").param("productora", propia.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(publicado.id().intValue())));
    }

    @Test
    void filtrarPorUnaProductoraSinEventosDevuelveListaVacia() throws Exception {
        Productora sinEventos = crearProductora();

        mockMvc.perform(get("/api/eventos").param("productora", sinEventos.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    private record Productora(Long id, Long idDuenio) {
    }

    private Productora crearProductora() {
        String sufijo = UUID.randomUUID().toString();
        Long duenio = usuarioService.registrarUsuario(new CrearUsuarioRequest(
                "organizador-" + sufijo + "@test.passly", "Organizador de Prueba", "passly1234",
                Rol.ORGANIZADOR)).id();
        Long id = productoraService.crearProductora(
                new CrearProductoraRequest("Productora " + sufijo, null, null, null), duenio).id();
        return new Productora(id, duenio);
    }

    private EventoDTO crearEvento(Productora productora) {
        return eventoService.crearEvento(new CrearEventoRequest(
                productora.id(), "Evento " + UUID.randomUUID(), "Fixture de CarteleraTest",
                OffsetDateTime.now().plusMonths(1), "Lugar de Prueba",
                List.of(new CrearTipoEntradaRequest("General", new BigDecimal("1000.00"), 10))
        ), productora.idDuenio());
    }

    private EventoDTO publicar(EventoDTO borrador, Productora productora) {
        return eventoService.publicarEvento(borrador.id(), productora.idDuenio());
    }
}
