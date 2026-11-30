package com.passly.facturacion.internal.web;

import com.passly.facturacion.FacturaNoEncontradaException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ManejadorDeErroresDeFacturacion {

    /** Sin factura o de otro comprador: 404 en los dos casos (no confirma que la orden exista). */
    @ExceptionHandler(FacturaNoEncontradaException.class)
    ProblemDetail sinFactura(FacturaNoEncontradaException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }
}
