package com.passly.seguridad.internal;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

/** PAS-52: un error que nadie maneja sale como 500 en ProblemDetail, con codigo y sin traza. */
class ErroresNoManejadosTest {

    private final ErroresNoManejados resolver = new ErroresNoManejados(JsonMapper.builder().build());

    @Test
    void unErrorInesperadoSaleComo500ConCodigoYSinTraza() throws Exception {
        var respuesta = new MockHttpServletResponse();

        var vista = resolver.resolveException(new MockHttpServletRequest("GET", "/api/x"), respuesta, null,
                new NullPointerException("detalle interno que no tiene que salir"));

        assertThat(vista).isNotNull();
        assertThat(respuesta.getStatus()).isEqualTo(500);
        assertThat(respuesta.getContentType()).startsWith("application/problem+json");
        String cuerpo = respuesta.getContentAsString();
        assertThat(cuerpo).contains("\"codigo\"", "\"status\":500")
                .doesNotContain("NullPointerException", "detalle interno", "at com.passly");
    }

    @Test
    void losErroresDeSeguridadSiguenDeLargoHastaSuFiltro() {
        var vista = resolver.resolveException(new MockHttpServletRequest(), new MockHttpServletResponse(), null,
                new AccessDeniedException("no"));

        assertThat(vista).isNull();
    }

    @Test
    void correDespuesDeLosResolversDeSpring() {
        assertThat(resolver.getOrder()).isEqualTo(org.springframework.core.Ordered.LOWEST_PRECEDENCE);
    }
}
