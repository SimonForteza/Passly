package com.passly.facturacion;

/**
 * La orden no tiene factura registrada, o no es de quien pregunta. Es <b>404</b> en los dos casos,
 * con el mismo criterio que las ordenes ajenas en Ventas: un 403 confirmaria que la orden existe.
 *
 * <p>Para el comprador de la orden, un 404 significa que la factura todavia esta en tramite: el
 * mensaje {@code orden.pagada} aun no se proceso, o AFIP fallo tecnicamente y la cola lo reintenta.
 */
public class FacturaNoEncontradaException extends RuntimeException {

    public FacturaNoEncontradaException(Long idOrden) {
        super("No hay una factura registrada para la orden " + idOrden);
    }
}
