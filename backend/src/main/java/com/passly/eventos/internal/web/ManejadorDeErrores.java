package com.passly.eventos.internal.web;

import com.passly.eventos.ArchivoDePortadaInvalidoException;
import com.passly.eventos.EdicionDeEventoInvalidaException;
import com.passly.eventos.PortadaNoEncontradaException;
import com.passly.eventos.PrecondicionFallidaException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import com.passly.eventos.EventoNoEncontradoException;
import com.passly.eventos.ProductoraNoGestionableException;
import com.passly.eventos.TipoEntradaNoEncontradoException;
import com.passly.eventos.TransicionDeEstadoInvalidaException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

/**
 * Mapea las excepciones de dominio a respuestas HTTP usando {@link ProblemDetail} (RFC 9457,
 * nativo de Spring desde Boot 3).
 *
 * <p>Sin esto la demo muestra stack traces; con esto, el <b>409</b> al intentar republicar un
 * evento es la evidencia mas visible de que hay una regla de negocio real detras del endpoint.
 */
@RestControllerAdvice
class ManejadorDeErrores {

    @ExceptionHandler(ArchivoDePortadaInvalidoException.class)
    ProblemDetail portadaInvalida(ArchivoDePortadaInvalidoException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(PortadaNoEncontradaException.class)
    ProblemDetail sinPortada(PortadaNoEncontradaException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    /**
     * El archivo supera {@code spring.servlet.multipart.max-file-size}: lo corta el contenedor
     * antes de llegar al controller, sin leerlo entero en memoria (PAS-47).
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ProblemDetail archivoDemasiadoGrande(MaxUploadSizeExceededException ex) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.CONTENT_TOO_LARGE, "La imagen supera el maximo de 2 MB");
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    ProblemDetail faltaArchivo(MissingServletRequestPartException ex) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Falta el archivo de la portada (campo \"archivo\")");
    }

    @ExceptionHandler(EventoNoEncontradoException.class)
    ProblemDetail evento(EventoNoEncontradoException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(TipoEntradaNoEncontradoException.class)
    ProblemDetail tipoEntrada(TipoEntradaNoEncontradoException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    /** El recurso existe pero su estado no admite la operacion: 409, no 404. */
    @ExceptionHandler(TransicionDeEstadoInvalidaException.class)
    ProblemDetail transicionInvalida(TransicionDeEstadoInvalidaException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    /**
     * Una edicion (datos del evento, tipo de entrada, o su cupo) no es valida dado el estado o los
     * datos actuales: 409, misma familia que {@link #transicionInvalida} pero sin que haya una
     * transicion de estado de por medio (PAS-19).
     */
    @ExceptionHandler(EdicionDeEventoInvalidaException.class)
    ProblemDetail edicionInvalida(EdicionDeEventoInvalidaException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
    }

    /**
     * Quien opera no gestiona esa productora: <b>403</b>, no 404.
     *
     * <p>Es el error que hace visible el aislamiento entre productoras, y por eso es el mas
     * importante de la demo: una productora no puede publicar la fiesta de otra. No se devuelve 404
     * para ocultar la existencia del evento porque los eventos estan en una cartelera publica.
     */
    @ExceptionHandler(ProductoraNoGestionableException.class)
    ProblemDetail productoraNoGestionable(ProductoraNoGestionableException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    /**
     * Falta un header obligatorio (por ejemplo {@code Idempotency-Key}): <b>400</b>.
     *
     * <p>Hasta PAS-52 respondia 401 porque el unico header obligatorio era el de la identidad del
     * actor, que despues reemplazo Spring Security. Como este advice es global, el 401 terminaba
     * apareciendo en cualquier header faltante.
     */
    @ExceptionHandler(MissingRequestHeaderException.class)
    ProblemDetail faltaHeader(MissingRequestHeaderException ex) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Falta el header " + ex.getHeaderName());
    }

    /** El If-Match no coincide con la revision actual del evento: 412 (PAS-52). */
    @ExceptionHandler(PrecondicionFallidaException.class)
    ProblemDetail precondicionFallida(PrecondicionFallidaException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.PRECONDITION_FAILED, ex.getMessage());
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
