package com.passly.seguridad.internal;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Reemplaza el {@code /error} de Spring Boot para que tambien responda en ProblemDetail (PAS-52).
 *
 * <p>Llegan aca los errores que Spring resuelve con {@code sendError} y no con un advice: ruta
 * inexistente (404), metodo no permitido (405), JSON mal formado o parametro de tipo invalido
 * (400), tipo de contenido no soportado (415). Los advices de cada modulo corren antes y no se
 * tocan: este controller solo le da forma a lo que ninguno manejo. Nunca incluye la traza.
 */
@RestController
class ErroresComoProblemDetail implements ErrorController {

    @RequestMapping("${server.error.path:/error}")
    ResponseEntity<ProblemDetail> error(HttpServletRequest request) {
        Object codigo = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        HttpStatus status = codigo instanceof Integer numero && HttpStatus.resolve(numero) != null
                ? HttpStatus.resolve(numero)
                : HttpStatus.INTERNAL_SERVER_ERROR;

        ProblemDetail problema = ProblemDetail.forStatusAndDetail(status, mensaje(status));
        if (request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) instanceof String ruta) {
            problema.setInstance(URI.create(ruta));
        }
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problema);
    }

    static String mensaje(HttpStatus status) {
        return switch (status) {
            case BAD_REQUEST -> "La solicitud no es válida. Revisá el formato de los datos enviados.";
            case NOT_FOUND -> "El recurso pedido no existe.";
            case METHOD_NOT_ALLOWED -> "Ese método no está permitido para este recurso.";
            case NOT_ACCEPTABLE -> "No hay una representación aceptable para este recurso.";
            case UNSUPPORTED_MEDIA_TYPE -> "El tipo de contenido enviado no está soportado.";
            case CONTENT_TOO_LARGE -> "El cuerpo de la solicitud es demasiado grande.";
            default -> status.is5xxServerError()
                    ? "Tuvimos un problema de nuestro lado. Intentá de nuevo en unos minutos."
                    : status.getReasonPhrase();
        };
    }
}
