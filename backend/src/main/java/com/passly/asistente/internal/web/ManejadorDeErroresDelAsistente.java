package com.passly.asistente.internal.web;

import com.passly.asistente.AsistenteNoDisponibleException;
import com.passly.asistente.LimiteDelAsistenteException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

/**
 * Errores del asistente como ProblemDetail (RFC 9457). Acotado a {@link AsistenteController}.
 *
 * <p>El {@code detail} de la 503 es un mensaje para la persona, no un error tecnico: la web lo
 * muestra tal cual. El motivo real (sin key, timeout, respuesta rechazada) queda en el log.
 */
@RestControllerAdvice(assignableTypes = AsistenteController.class)
class ManejadorDeErroresDelAsistente {

    @ExceptionHandler(AsistenteNoDisponibleException.class)
    ProblemDetail noDisponible(AsistenteNoDisponibleException ex) {
        ProblemDetail detalle = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
        detalle.setTitle("Asistente no disponible");
        return detalle;
    }

    @ExceptionHandler(LimiteDelAsistenteException.class)
    ResponseEntity<ProblemDetail> limite(LimiteDelAsistenteException ex) {
        ProblemDetail detalle = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
        detalle.setTitle("Demasiados pedidos");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, "60")
                .body(detalle);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validacion(MethodArgumentNotValidException ex) {
        ProblemDetail detalle = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Uno o mas campos no son validos");
        Map<String, String> errores = new HashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(
                error -> errores.put(error.getField(), error.getDefaultMessage()));
        detalle.setProperty("errores", errores);
        return detalle;
    }
}
