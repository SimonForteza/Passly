package com.passly.seguridad;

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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Las pruebas del eje D (PAS-53), que la catedra corre en vivo: rate limiting del login, headers
 * y cookie, <b>BOLA/IDOR</b>, <b>BFLA</b>, <b>mass assignment</b>, <b>SQLi y XSS</b>, y que los
 * logs no tengan secretos.
 *
 * <p>Sobre la pila HTTP completa (filtros de Spring Security, controllers, Postgres real). El
 * puerto definido es para que la compra cobre de verdad contra el mock de la pasarela, igual que
 * en {@code ConfirmarCompraTest}. Los casos de BOLA usan {@code user(id)} para elegir quien opera,
 * como el resto de los tests de integracion; el login y los logs pasan por el JWT real.
 *
 * <p>La regla de BOLA es siempre la misma: el recurso ajeno da <b>403 o 404, nunca el dato</b>.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
        properties = {
                "server.port=18087",
                "passly.pagos.pasarela.base-url=http://localhost:18087",
                "passly.facturacion.consumidor-activo=false",
                "passly.mensajeria.publicador-activo=false",
                "passly.mensajeria.consumidores-ticket-activos=false"})
@ExtendWith(OutputCaptureExtension.class)
class PruebasDeSeguridadTest {

    private static final String CLAVE = "passly1234";
    private static final String TARJETA = "4242424242424242";
    /** Cada test de login sale de otra IP: el limite por IP es del contexto entero, no del test. */
    private static final AtomicInteger IP = new AtomicInteger(10);

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private UsuarioService usuarioService;
    @Autowired
    private ProductoraService productoraService;
    @Autowired
    private EventoService eventoService;
    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    // ------------------------------------------------------------- rate limiting del login

    @Test
    void cincoIntentosFallidosDan429ConRetryAfterYNiLaClaveCorrectaPasa() throws Exception {
        UsuarioDTO victima = registrar(Rol.COMPRADOR);
        RequestPostProcessor desde = desdeOtraIp();

        for (int i = 0; i < 5; i++) {
            login(victima.email(), "adivinando-" + i, desde).andExpect(status().isUnauthorized());
        }

        login(victima.email(), CLAVE, desde)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.detail").value(containsString("Demasiados intentos")))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void elBloqueoEsDeEsaCuentaYUnLoginCorrectoReiniciaElContador() throws Exception {
        UsuarioDTO victima = registrar(Rol.COMPRADOR);
        UsuarioDTO otra = registrar(Rol.COMPRADOR);
        RequestPostProcessor desde = desdeOtraIp();

        for (int i = 0; i < 4; i++) {
            login(victima.email(), "mal", desde).andExpect(status().isUnauthorized());
        }
        // Un acierto antes del limite borra las fallas: entrar bien no suma.
        login(victima.email(), CLAVE, desde).andExpect(status().isOk());
        for (int i = 0; i < 4; i++) {
            login(victima.email(), "mal", desde).andExpect(status().isUnauthorized());
        }
        login(victima.email(), CLAVE, desde).andExpect(status().isOk());

        for (int i = 0; i < 5; i++) {
            login(victima.email(), "mal", desde).andExpect(status().isUnauthorized());
        }
        login(victima.email(), CLAVE, desde).andExpect(status().isTooManyRequests());
        // Otra cuenta desde la misma IP sigue pudiendo entrar.
        login(otra.email(), CLAVE, desde).andExpect(status().isOk());
    }

    @Test
    void unaIpQuePruebaMuchasCuentasTambienSeFrena() throws Exception {
        RequestPostProcessor desde = desdeOtraIp();
        for (int i = 0; i < 30; i++) {
            login("nadie-" + i + "@test.passly", "mal", desde).andExpect(status().isUnauthorized());
        }
        login("otra-mas@test.passly", "mal", desde).andExpect(status().isTooManyRequests());
    }

    /**
     * El limite por IP no se saltea inventando un X-Forwarded-For. Servidor real (la IP la resuelve
     * RemoteIpValve de Tomcat, que MockMvc no corre): el pedido llega como de un proxy interno
     * (127.0.0.1) que agrego la IP real del cliente al final; el valor de la izquierda, el que
     * escribe el atacante, cambia en cada intento y no le sirve.
     */
    @Test
    void unXForwardedForInventadoNoSalteaElLimitePorIp() throws Exception {
        String ipReal = "203.0.113." + IP.incrementAndGet();
        HttpClient cliente = HttpClient.newHttpClient();
        java.util.function.IntFunction<HttpResponse<String>> intento = i -> {
            try {
                return cliente.send(HttpRequest.newBuilder(URI.create("http://localhost:18087/api/auth/login"))
                                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                                .header("X-Forwarded-For", "198.51.100." + (i % 250) + ", " + ipReal)
                                .POST(HttpRequest.BodyPublishers.ofString(
                                        "{\"email\":\"xff-" + i + "-" + UUID.randomUUID() + "@test.passly\",\"password\":\"mal\"}"))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        };

        for (int i = 0; i < 30; i++) {
            assertThat(intento.apply(i).statusCode()).isEqualTo(401);
        }
        assertThat(intento.apply(30).statusCode()).isEqualTo(429);
    }

    // ------------------------------------------------------------- headers y cookie

    @Test
    void laApiRespondeConLosHeadersDeSeguridad() throws Exception {
        mockMvc.perform(get("/api/eventos").secure(true))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy", containsString("default-src 'none'")))
                .andExpect(header().string("Content-Security-Policy", containsString("frame-ancestors 'none'")))
                .andExpect(header().string("Strict-Transport-Security", containsString("max-age=31536000")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(header().string("Cross-Origin-Resource-Policy", "same-origin"));
        // La portada si la puede embeber el front desde otro origen (PAS-61).
        mockMvc.perform(get("/api/eventos/999999/portada"))
                .andExpect(header().string("Cross-Origin-Resource-Policy", "cross-origin"));

        // Por HTTP no se manda HSTS: el navegador lo ignoraria igual.
        mockMvc.perform(get("/api/eventos"))
                .andExpect(header().doesNotExist("Strict-Transport-Security"));
    }

    @Test
    void laCookieDeSesionEsHttpOnlySecureYSameSite() throws Exception {
        // Servidor real: MockMvc no arma el Set-Cookie del contenedor.
        HttpResponse<String> respuesta = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://localhost:18087/api/ventas/invitados/carrito")).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        String cookie = respuesta.headers().allValues(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("JSESSIONID="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No hubo Set-Cookie de JSESSIONID: " + respuesta.headers()));
        assertThat(cookie).contains("HttpOnly").contains("Secure").containsIgnoringCase("SameSite=Lax");
    }

    /**
     * DEF-013: Spring Security cambiaba el id de sesion en cada request autenticado. Si el navegador
     * perdia una respuesta (F5 con un request en vuelo), volvia con la cookie anterior, Tomcat ya la
     * habia descartado y el carrito aparecia vacio. Con el id estable, la cookie vieja sigue sirviendo.
     */
    @Test
    void elIdDeSesionNoRotaYUnaCookieAnteriorSigueViendoElCarrito() throws Exception {
        UsuarioDTO comprador = registrar(Rol.COMPRADOR);
        Long idTipo = eventoPublicado().tiposEntrada().get(0).id();
        String jwt = JsonPath.read(login(comprador.email(), CLAVE, desdeOtraIp()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.token");
        HttpClient cliente = HttpClient.newHttpClient();
        String base = "http://localhost:18087/api/ventas/carrito";

        HttpResponse<String> alta = cliente.send(HttpRequest.newBuilder(URI.create(base + "/items"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .POST(HttpRequest.BodyPublishers.ofString("{\"idTipoEntrada\":" + idTipo + ",\"cantidad\":1}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(alta.statusCode()).isEqualTo(200);
        String cookie = alta.headers().allValues(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("JSESSIONID="))
                .map(c -> c.substring(0, c.indexOf(';')))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No hubo Set-Cookie de JSESSIONID"));

        for (int vez = 1; vez <= 2; vez++) {
            HttpResponse<String> consulta = cliente.send(HttpRequest.newBuilder(URI.create(base))
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                            .header(HttpHeaders.COOKIE, cookie)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(consulta.statusCode()).isEqualTo(200);
            assertThat(consulta.headers().allValues(HttpHeaders.SET_COOKIE))
                    .as("el id de sesion no tiene que cambiar en la consulta %d", vez)
                    .noneMatch(c -> c.startsWith("JSESSIONID="));
            assertThat(JsonPath.<List<Object>>read(consulta.body(), "$.items"))
                    .as("la cookie original sigue viendo el carrito en la consulta %d", vez)
                    .hasSize(1);
        }
    }

    @Test
    void corsNoAceptaOtrosOrigenes() throws Exception {
        mockMvc.perform(get("/api/eventos").header(HttpHeaders.ORIGIN, "https://sitio-malicioso.example"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    // ------------------------------------------------------------- BOLA / IDOR

    @Test
    void unCompradorNoVeLaOrdenNiLosTicketsNiElHistorialDeOtro() throws Exception {
        UsuarioDTO duenio = registrar(Rol.COMPRADOR);
        UsuarioDTO ajeno = registrar(Rol.COMPRADOR);
        Long idOrden = comprar(duenio, eventoPublicado().tiposEntrada().get(0).id());

        mockMvc.perform(get("/api/ventas/ordenes/" + idOrden).with(como(duenio))).andExpect(status().isOk());

        mockMvc.perform(get("/api/ventas/ordenes/" + idOrden).with(como(ajeno)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.items").doesNotExist());
        mockMvc.perform(get("/api/tickets/ordenes/" + idOrden).with(como(ajeno)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/ventas/compradores/" + duenio.id() + "/ordenes").with(como(ajeno)))
                .andExpect(status().isForbidden());
    }

    @Test
    void unUsuarioNoLeeElPerfilDeOtro() throws Exception {
        UsuarioDTO duenio = registrar(Rol.COMPRADOR);
        UsuarioDTO ajeno = registrar(Rol.ORGANIZADOR);
        UsuarioDTO admin = registrar(Rol.ADMIN);

        mockMvc.perform(get("/api/usuarios/" + duenio.id()).with(como(ajeno)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.email").doesNotExist());
        mockMvc.perform(get("/api/usuarios/" + duenio.id()).with(como(duenio))).andExpect(status().isOk());
        mockMvc.perform(get("/api/usuarios/" + duenio.id()).with(como(admin))).andExpect(status().isOk());
    }

    @Test
    void unaProductoraNoVeNiTocaLoDeOtra() throws Exception {
        UsuarioDTO organizadorA = registrar(Rol.ORGANIZADOR);
        UsuarioDTO organizadorB = registrar(Rol.ORGANIZADOR);
        Long productoraA = crearProductora(organizadorA);
        Long productoraB = crearProductora(organizadorB);
        EventoDTO borradorA = crearEvento(productoraA, organizadorA, "Borrador de A");
        EventoDTO publicadoA = eventoService.publicarEvento(
                crearEvento(productoraA, organizadorA, "Publicado de A").id(), organizadorA.id());
        Long invitacionA = JsonPath.<Integer>read(mockMvc.perform(post("/api/productoras/" + productoraA + "/invitaciones")
                        .with(como(organizadorA)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"staff-" + UUID.randomUUID() + "@test.passly\",\"rolEnProductora\":\"STAFF\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id").longValue();
        RequestPostProcessor b = como(organizadorB);

        // Lectura: el padron, los borradores y las invitaciones de A.
        mockMvc.perform(get("/api/productoras/" + productoraA + "/miembros").with(b)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/productoras/" + productoraA + "/eventos").with(b)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/productoras/" + productoraA + "/invitaciones").with(b)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/eventos/" + borradorA.id()).with(b))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.nombre").doesNotExist());

        // Escritura sobre los eventos de A.
        mockMvc.perform(put("/api/eventos/" + borradorA.id()).with(b).contentType(MediaType.APPLICATION_JSON)
                        .content(edicion("Lo edita B")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/eventos/" + borradorA.id() + "/publicacion").with(b)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/eventos/" + publicadoA.id() + "/cancelacion").with(b)).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/eventos/" + publicadoA.id() + "/portada").with(b)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/eventos/" + publicadoA.id() + "/tipos-entrada/"
                        + publicadoA.tiposEntrada().get(0).id() + "/ampliacion-de-cupo").with(b)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"cantidad\":1000}"))
                .andExpect(status().isForbidden());

        // Miembros e invitaciones de A, por la productora de A y "colando" la de B.
        mockMvc.perform(post("/api/productoras/" + productoraA + "/miembros").with(b).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + organizadorB.email() + "\",\"rolEnProductora\":\"DUENIO\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/productoras/" + productoraA + "/invitaciones").with(b).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"intruso@test.passly\",\"rolEnProductora\":\"DUENIO\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/productoras/" + productoraA + "/invitaciones/" + invitacionA).with(b))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/productoras/" + productoraB + "/invitaciones/" + invitacionA).with(b))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/productoras/" + productoraB + "/invitaciones/" + invitacionA + "/reenvio").with(b))
                .andExpect(status().isNotFound());

        // Validar entradas en la puerta de un evento ajeno.
        mockMvc.perform(post("/api/accesos/validaciones").with(b).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idEvento\":" + publicadoA.id() + ",\"contenidoQr\":\"cualquiera\"}"))
                .andExpect(status().isForbidden());

        // Nada de lo anterior cambio el evento de A.
        mockMvc.perform(get("/api/eventos/" + borradorA.id()).with(como(organizadorA)))
                .andExpect(jsonPath("$.nombre").value("Borrador de A"))
                .andExpect(jsonPath("$.estado").value("BORRADOR"));
    }

    @Test
    void unCompradorNoCobraNiRevierteElPagoDeOtro() throws Exception {
        UsuarioDTO comprador = registrar(Rol.COMPRADOR);

        mockMvc.perform(post("/api/pagos/1/reversion").with(como(comprador))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/pagos").with(como(comprador)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"monto": 100, "moneda": "ARS", "referencia": "ataque",
                                 "tarjeta": {"numero": "4242424242424242", "titular": "X", "vencimiento": "12/29", "codigoSeguridad": "123"}}
                                """))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------- BFLA

    @Test
    void unCompradorNoLlegaAOperacionesDeOrganizadorNiDeAdmin() throws Exception {
        UsuarioDTO comprador = registrar(Rol.COMPRADOR);
        UsuarioDTO organizador = registrar(Rol.ORGANIZADOR);
        Long productora = crearProductora(organizador);
        EventoDTO evento = eventoService.publicarEvento(
                crearEvento(productora, organizador, "Para BFLA").id(), organizador.id());
        RequestPostProcessor c = como(comprador);

        List<MockHttpServletRequestBuilder> deOrganizador = List.of(
                post("/api/eventos").contentType(MediaType.APPLICATION_JSON).content(nuevoEvento(productora, "Lo crea un comprador")),
                put("/api/eventos/" + evento.id()).contentType(MediaType.APPLICATION_JSON).content(edicion("Lo edita un comprador")),
                post("/api/eventos/" + evento.id() + "/publicacion"),
                post("/api/eventos/" + evento.id() + "/cancelacion"),
                delete("/api/eventos/" + evento.id() + "/portada"),
                post("/api/eventos/" + evento.id() + "/tipos-entrada").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Gratis\",\"precio\":0.01,\"cupoTotal\":100}"),
                post("/api/accesos/validaciones").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idEvento\":" + evento.id() + ",\"contenidoQr\":\"x\"}"),
                post("/api/pagos/1/reversion"),
                get("/api/usuarios"));
        for (MockHttpServletRequestBuilder pedido : deOrganizador) {
            mockMvc.perform(pedido.with(c)).andExpect(status().isForbidden());
        }

        // Un organizador tampoco llega a lo de ADMIN.
        mockMvc.perform(get("/api/usuarios").with(como(organizador))).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/usuarios").with(como(organizador)).contentType(MediaType.APPLICATION_JSON)
                        .content(alta("ADMIN", 1)))
                .andExpect(status().isForbidden());

        // Y el evento sigue publicado y sin el tipo de entrada "Gratis".
        mockMvc.perform(get("/api/eventos/" + evento.id()))
                .andExpect(jsonPath("$.estado").value("PUBLICADO"))
                .andExpect(jsonPath("$.tiposEntrada", hasSize(2)));
    }

    // ------------------------------------------------------------- mass assignment

    @Test
    void elAltaPublicaNoDejaElegirseAdminNiPisarCamposInternos() throws Exception {
        // Un anonimo que pide rol ADMIN: 401 (no hay a quien autorizar), y la cuenta no se crea.
        String altaComoAdmin = alta("ADMIN", 1);
        mockMvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content(altaComoAdmin))
                .andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuarios.usuario WHERE email = ?", Long.class,
                JsonPath.<String>read(altaComoAdmin, "$.email"))).isZero();

        String email = "masivo-" + UUID.randomUUID() + "@test.passly";
        String cuerpo = mockMvc.perform(post("/api/usuarios").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email": "%s", "nombre": "Mass Assignment", "password": "%s", "rol": "COMPRADOR",
                         "id": 1, "activo": false, "passwordHash": "$2a$10$hackeado", "productoras": [1]}
                        """.formatted(email, CLAVE)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rol").value("COMPRADOR"))
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<Integer>read(cuerpo, "$.id").longValue()).isNotEqualTo(1L);
        // El hash no se tomo del JSON: la contraseña que vale es la que se mando.
        login(email, CLAVE, desdeOtraIp()).andExpect(status().isOk());
    }

    @Test
    void crearUnEventoIgnoraElEstadoElIdYElCupoVendido() throws Exception {
        UsuarioDTO organizador = registrar(Rol.ORGANIZADOR);
        Long productora = crearProductora(organizador);

        String cuerpo = mockMvc.perform(post("/api/eventos").with(como(organizador)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id": 1, "estado": "PUBLICADO", "version": 99, "idProductora": %d,
                                 "nombre": "Mass Assignment", "fechaHora": "2030-01-01T20:00:00Z", "lugar": "Club",
                                 "tiposEntrada": [ {"id": 1, "nombre": "General", "precio": 1000, "cupoTotal": 100,
                                                    "cupoDisponible": 0, "cupoVendido": 100} ]}
                                """.formatted(productora)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("BORRADOR"))
                .andExpect(jsonPath("$.tiposEntrada[0].cupoDisponible").value(100))
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<Integer>read(cuerpo, "$.id").longValue()).isNotEqualTo(1L);
    }

    @Test
    void editarUnEventoNoCambiaSuEstadoNiSuProductora() throws Exception {
        UsuarioDTO organizador = registrar(Rol.ORGANIZADOR);
        Long productora = crearProductora(organizador);
        Long otraProductora = crearProductora(registrar(Rol.ORGANIZADOR));
        EventoDTO evento = crearEvento(productora, organizador, "Original");

        mockMvc.perform(put("/api/eventos/" + evento.id()).with(como(organizador)).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "Editado", "fechaHora": "2030-01-01T20:00:00Z", "lugar": "Club",
                                 "estado": "CANCELADO", "idProductora": %d, "organizador": {"id": %d}}
                                """.formatted(otraProductora, otraProductora)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Editado"))
                .andExpect(jsonPath("$.estado").value("BORRADOR"))
                .andExpect(jsonPath("$.organizador.id").value(productora));
    }

    @Test
    void elCarritoIgnoraElPrecioQueMandaElCliente() throws Exception {
        UsuarioDTO comprador = registrar(Rol.COMPRADOR);
        EventoDTO evento = eventoPublicado();
        Long idTipo = evento.tiposEntrada().get(0).id();
        MockHttpSession sesion = new MockHttpSession();

        mockMvc.perform(post("/api/ventas/carrito/items").with(como(comprador)).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idTipoEntrada\":" + idTipo + ",\"cantidad\":2,\"precioUnitario\":1,\"precio\":1,\"total\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].precioUnitario").value(1000.00))
                .andExpect(jsonPath("$.total").value(2000.00));
    }

    // ------------------------------------------------------------- inyeccion

    @Test
    void sqlInjectionEnElLoginNoEntra() throws Exception {
        RequestPostProcessor desde = desdeOtraIp();
        for (String email : List.of("' OR '1'='1", "admin@passly.test' --", "\" OR 1=1; --")) {
            login(email, "' OR '1'='1", desde)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.token").doesNotExist());
        }
    }

    @Test
    void sqlInjectionEnParametrosYCamposSeTrataComoDato() throws Exception {
        // 400 (el ProblemDetail lo arma /error, que MockMvc no recorre: ver ProblemDetailsTest).
        mockMvc.perform(get("/api/eventos").param("productora", "1 OR 1=1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/eventos/1;DROP TABLE eventos.evento")).andExpect(status().is4xxClientError());

        UsuarioDTO organizador = registrar(Rol.ORGANIZADOR);
        Long productora = crearProductora(organizador);
        String malicioso = "Fiesta'); DROP TABLE eventos.evento; --";
        String cuerpo = mockMvc.perform(post("/api/eventos").with(como(organizador)).contentType(MediaType.APPLICATION_JSON)
                        .content(nuevoEvento(productora, malicioso)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long id = JsonPath.<Integer>read(cuerpo, "$.id").longValue();

        mockMvc.perform(get("/api/eventos/" + id).with(como(organizador)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value(malicioso));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM eventos.evento", Long.class)).isPositive();
    }

    @Test
    void xssSeGuardaComoTextoYSaleComoJsonSinInterpretar() throws Exception {
        UsuarioDTO organizador = registrar(Rol.ORGANIZADOR);
        Long productora = crearProductora(organizador);
        String script = "<script>alert('xss')</script><img src=x onerror=alert(1)>";

        String cuerpo = mockMvc.perform(post("/api/eventos").with(como(organizador)).contentType(MediaType.APPLICATION_JSON)
                        .content(nuevoEvento(productora, script)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long id = JsonPath.<Integer>read(cuerpo, "$.id").longValue();

        // Se devuelve tal cual como dato JSON (React lo escapa al pintarlo), nunca como HTML.
        mockMvc.perform(get("/api/eventos/" + id).with(como(organizador)))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(jsonPath("$.nombre").value(script));

        // Un logo con javascript: ni se guarda.
        mockMvc.perform(post("/api/productoras").with(como(organizador)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreComercial\":\"XSS " + UUID.randomUUID() + "\",\"logoUrl\":\"javascript:alert(1)\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.logoUrl").exists());
    }

    // ------------------------------------------------------------- logs

    @Test
    void losLogsNoTienenContraseniasTokensNiTarjetas(CapturedOutput salida) throws Exception {
        UsuarioDTO comprador = registrar(Rol.COMPRADOR);
        RequestPostProcessor desde = desdeOtraIp();
        String claveIncorrecta = "ClaveIncorrecta-" + UUID.randomUUID();

        login(comprador.email(), claveIncorrecta, desde).andExpect(status().isUnauthorized());
        String jwt = JsonPath.read(login(comprador.email(), CLAVE, desde).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.token");
        mockMvc.perform(get("/api/usuarios/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/usuarios/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt + "x"))
                .andExpect(status().isUnauthorized());

        // Compra como invitado: el token de la orden solo lo recibe el comprador.
        MockHttpSession sesion = new MockHttpSession();
        mockMvc.perform(post("/api/ventas/invitados/carrito/items").session(sesion).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idTipoEntrada\":" + eventoPublicado().tiposEntrada().get(0).id() + ",\"cantidad\":1}"))
                .andExpect(status().isOk());
        String tokenInvitado = JsonPath.read(mockMvc.perform(post("/api/ventas/invitados/ordenes").session(sesion)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombre": "Invitada", "email": "invitada-%s@test.passly",
                                 "tarjeta": {"numero": "%s", "titular": "Invitada", "vencimiento": "12/29", "codigoSeguridad": "987"}}
                                """.formatted(UUID.randomUUID(), TARJETA)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.token");
        mockMvc.perform(get("/api/ventas/invitados/orden").header("X-Orden-Token", tokenInvitado)).andExpect(status().isOk());

        assertThat(salida.getAll())
                .doesNotContain(claveIncorrecta)
                .doesNotContain(CLAVE)
                .doesNotContain(jwt)
                .doesNotContain(jwt.substring(jwt.lastIndexOf('.') + 1))
                .doesNotContain(tokenInvitado)
                .doesNotContain(TARJETA)
                .doesNotContainPattern(CODIGO_DE_SEGURIDAD_EN_UN_LOG);
    }

    /**
     * DEF-007: el codigo de seguridad se busca junto al nombre de su campo (JSON, toString de un
     * record o clave=valor). Buscar solo sus tres digitos fallaba cuando aparecian por azar en
     * una hora o en un id.
     */
    private static final Pattern CODIGO_DE_SEGURIDAD_EN_UN_LOG =
            Pattern.compile("(?i)(codigoSeguridad|security_?code|cvv)\\W{0,5}987");

    @Test
    void elPatronDelCodigoDeSeguridadDetectaUnaFiltracionYNoUnaHora() {
        assertThat(List.of("{\"codigoSeguridad\": \"987\"}", "DatosDeTarjetaDTO[codigoSeguridad=987]", "security_code: 987"))
                .allMatch(linea -> CODIGO_DE_SEGURIDAD_EN_UN_LOG.matcher(linea).find());
        assertThat(CODIGO_DE_SEGURIDAD_EN_UN_LOG.matcher("2026-11-29T21:02:51.987Z orden 987").find()).isFalse();
    }

    // ------------------------------------------------------------- fixtures

    private UsuarioDTO registrar(Rol rol) {
        return usuarioService.registrarUsuario(new CrearUsuarioRequest(
                rol.name().toLowerCase() + "-" + UUID.randomUUID() + "@test.passly", "Usuario de Seguridad", CLAVE, rol));
    }

    private Long crearProductora(UsuarioDTO duenio) {
        return productoraService.crearProductora(
                new CrearProductoraRequest("Productora " + UUID.randomUUID(), null, null, null), duenio.id()).id();
    }

    private EventoDTO crearEvento(Long productora, UsuarioDTO organizador, String nombre) {
        return eventoService.crearEvento(new CrearEventoRequest(productora, nombre, "Fixture de seguridad",
                OffsetDateTime.now().plusMonths(1), "Club",
                List.of(new CrearTipoEntradaRequest("General", new BigDecimal("1000.00"), 50),
                        new CrearTipoEntradaRequest("VIP", new BigDecimal("2000.00"), 10))), organizador.id());
    }

    private EventoDTO eventoPublicado() {
        UsuarioDTO organizador = registrar(Rol.ORGANIZADOR);
        return eventoService.publicarEvento(
                crearEvento(crearProductora(organizador), organizador, "A la venta").id(), organizador.id());
    }

    private Long comprar(UsuarioDTO comprador, Long idTipo) throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        mockMvc.perform(post("/api/ventas/carrito/items").with(como(comprador)).session(sesion)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"idTipoEntrada\":" + idTipo + ",\"cantidad\":1}"))
                .andExpect(status().isOk());
        String cuerpo = mockMvc.perform(post("/api/ventas/ordenes").with(como(comprador)).session(sesion)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tarjeta": {"numero": "%s", "titular": "Comprador", "vencimiento": "12/29", "codigoSeguridad": "123"}}
                                """.formatted(TARJETA)))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, startsWith("/api/ventas/ordenes/")))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Integer>read(cuerpo, "$.id").longValue();
    }

    private static RequestPostProcessor como(UsuarioDTO usuario) {
        return user(String.valueOf(usuario.id())).roles(usuario.rol().name());
    }

    private static RequestPostProcessor desdeOtraIp() {
        String ip = "10.53.0." + IP.incrementAndGet();
        return pedido -> {
            pedido.setRemoteAddr(ip);
            return pedido;
        };
    }

    private ResultActions login(String email, String password, RequestPostProcessor desde) throws Exception {
        return mockMvc.perform(post("/api/auth/login").with(desde).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":" + json(email) + ",\"password\":" + json(password) + "}"));
    }

    private static String json(String texto) {
        return "\"" + texto.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String nuevoEvento(Long productora, String nombre) {
        return """
                {"idProductora": %d, "nombre": %s, "descripcion": %s, "fechaHora": "2030-01-01T20:00:00Z", "lugar": "Club",
                 "tiposEntrada": [ {"nombre": "General", "precio": 1000, "cupoTotal": 100} ]}
                """.formatted(productora, json(nombre), json(nombre));
    }

    private static String edicion(String nombre) {
        return "{\"nombre\":" + json(nombre) + ",\"fechaHora\":\"2030-01-01T20:00:00Z\",\"lugar\":\"Club\"}";
    }

    private static String alta(String rol, int id) {
        return """
                {"email": "alta-%s@test.passly", "nombre": "Alta", "password": "%s", "rol": "%s", "id": %d}
                """.formatted(UUID.randomUUID(), CLAVE, rol, id);
    }
}
