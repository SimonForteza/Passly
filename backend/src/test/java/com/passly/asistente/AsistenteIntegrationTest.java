package com.passly.asistente;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * El asistente de IA de punta a punta por HTTP, con el gateway <b>caido</b> (PAS-57): es el caso
 * del entorno sin API key y el que la catedra puede provocar apagando el servicio. Se espera el
 * fallback amable, rapido, y que la seguridad corte antes de llegar al gateway.
 *
 * <p>El puerto 1 no tiene a nadie escuchando: la conexion se rechaza en el acto.
 */
@SpringBootTest(properties = {
        "passly.asistente.gateway-url=http://127.0.0.1:1",
        "passly.facturacion.consumidor-activo=false"
})
class AsistenteIntegrationTest {

    private static final String PEDIDO = """
            {"nombre":"Jazz en el parque","lugar":"Parque Centenario",
             "fechaHora":"2027-03-20T22:00:00Z","notas":"trio en vivo"}""";

    @Autowired
    WebApplicationContext contexto;

    MockMvc mvc;

    @BeforeEach
    void armarMockMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @Test
    void sinSesionResponde401() throws Exception {
        mvc.perform(post("/api/asistente/descripciones").contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unCompradorNoPuedeUsarElAsistente() throws Exception {
        mvc.perform(post("/api/asistente/descripciones").with(user("5").roles("COMPRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isForbidden());
    }

    @Test
    void sinNombreResponde400ConElCampo() throws Exception {
        mvc.perform(post("/api/asistente/descripciones").with(user("5").roles("ORGANIZADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nombre\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre").exists());
    }

    @Test
    void conElGatewayCaidoRespondeRapidoUn503AmableEnProblemDetail() throws Exception {
        long inicio = System.currentTimeMillis();

        mvc.perform(post("/api/asistente/descripciones").with(user("5").roles("ORGANIZADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(PEDIDO))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Asistente no disponible"))
                .andExpect(jsonPath("$.detail").value(AsistenteNoDisponibleException.MENSAJE_PARA_LA_PERSONA));

        // Fallback sin hilos colgados: nunca mas que el timeout de 5 s del Adapter.
        org.assertj.core.api.Assertions.assertThat(System.currentTimeMillis() - inicio).isLessThan(6_000);
    }
}
