package com.passly.seguridad.internal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.multipart.MultipartException;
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
        // DEF-015 (Schemathesis): un Content-Type multipart sin boundary no es un error nuestro,
        // es un pedido mal formado. El archivo demasiado grande (413) ya lo resuelve Eventos antes.
        if (ex instanceof MultipartException) {
            return responder(response, HttpStatus.BAD_REQUEST, "Solicitud inválida",
                    "El cuerpo del pedido no se pudo leer: revisá el Content-Type.");
        }
        // Mismo caso con la URL: un query string mal armado (por ejemplo "?=1", sin nombre).
        if (ex instanceof org.apache.tomcat.util.http.InvalidParameterException) {
            return responder(response, HttpStatus.BAD_REQUEST, "Solicitud inválida",
                    "Los parámetros de la URL no tienen un formato válido.");
        }
        // DEF-016: si dos altas compiten por un dato unico (CUIT, nombre, email), la que pierde la
        // carrera choca con la restriccion de la base. Es un conflicto con un recurso existente
        // (409), no una falla del servidor. Cada modulo chequea antes; esto cubre la carrera. El
        // mensaje no dice que restriccion fue, para no filtrar el esquema.
        if (ex instanceof DataIntegrityViolationException) {
            log.info("Conflicto de integridad en {} {}: {}", request.getMethod(), request.getRequestURI(),
                    org.springframework.core.NestedExceptionUtils.getMostSpecificCause(ex).getClass().getSimpleName());
            return responder(response, HttpStatus.CONFLICT, "Conflicto",
                    "Ya existe un registro con esos datos.");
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

    private ModelAndView responder(HttpServletResponse response, HttpStatus status, String titulo, String detalle) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, detalle);
        problema.setTitle(titulo);
        try {
            response.setStatus(status.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            mapper.writeValue(response.getWriter(), problema);
        } catch (IOException | RuntimeException sinRespuesta) {
            log.warn("No se pudo escribir el ProblemDetail {}", status.value(), sinRespuesta);
        }
        return new ModelAndView();
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
