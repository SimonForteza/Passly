package com.passly.seguridad.internal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Red de seguridad del barrido de Problem Details (PAS-52): <b>ningun 500 sin ProblemDetail ni
 * stack trace</b>.
 *
 * <p>Corre <b>despues</b> de todos los {@code @RestControllerAdvice} y de los resolvers de Spring
 * (por eso es un {@link HandlerExceptionResolver} con la menor precedencia y no un advice mas con
 * {@code @ExceptionHandler(Exception.class)}: entre advices sin orden, cual gana depende del
 * orden de registro, y uno generico podria tapar el 409 o el 402 de un modulo). Solo le llega lo
 * que nadie mas supo manejar: responde 500 con un mensaje generico y un {@code codigo} que
 * tambien queda en el log, junto con la excepcion completa. Al cliente nunca le llega la traza.
 *
 * <p>Los errores de Spring Security pasan de largo a proposito: los resuelve su filtro (401 con
 * {@code WWW-Authenticate}, 403), que tambien responden en ProblemDetail
 * ({@link ConfiguracionDeSeguridad}).
 */
@Component
class ErroresNoManejados implements HandlerExceptionResolver, Ordered {

    private static final Logger log = LoggerFactory.getLogger(ErroresNoManejados.class);

    private final ObjectMapper mapper;

    ErroresNoManejados(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response,
                                         Object handler, Exception ex) {
        if (ex instanceof AccessDeniedException || ex instanceof AuthenticationException || response.isCommitted()) {
            return null;
        }
        String codigo = UUID.randomUUID().toString().substring(0, 8);
        log.error("Error no manejado [{}] en {} {}", codigo, request.getMethod(), request.getRequestURI(), ex);

        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Tuvimos un problema de nuestro lado. Intentá de nuevo en unos minutos. Código: " + codigo);
        problema.setTitle("Error interno");
        problema.setProperty("codigo", codigo);
        try {
            response.setStatus(HttpStatus.INTERNAL_SERVER_ERROR.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            mapper.writeValue(response.getWriter(), problema);
        } catch (IOException | RuntimeException sinRespuesta) {
            log.warn("No se pudo escribir el ProblemDetail [{}]", codigo, sinRespuesta);
        }
        return new ModelAndView();
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
