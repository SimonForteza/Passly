package com.passly.pagos;

/**
 * La pasarela de pago <b>no respondio</b>: caida, timeout, o conexion rechazada. A diferencia de
 * {@link PagoRechazadoException}, aca no hay ningun veredicto de negocio.
 *
 * <p>Se mapea a <b>503 Service Unavailable</b>, no a un 500 generico: el problema es un externo
 * caido, no un bug de Passly. Desde PAS-52 es tambien el <b>fallback</b> de la resiliencia
 * ({@code pagos.internal.ResilienciaDePasarela}): el {@link Motivo} dice por que se corto, y Ventas
 * lo usa para darle al comprador un mensaje claro, con el carrito intacto.
 */
public class PasarelaDePagoNoDisponibleException extends RuntimeException {

    /** Por que se activo el fallback. */
    public enum Motivo {
        /** La pasarela no contesto en 5 s. */
        TIMEOUT,
        /** El circuit breaker esta abierto: ni se intento, para no esperar contra un caido. */
        CIRCUITO_ABIERTO,
        /** Conexion rechazada o 5xx de la pasarela. */
        CAIDA,
        /** Demasiados cobros esperando a la pasarela al mismo tiempo. */
        SATURADA
    }

    private final Motivo motivo;

    public PasarelaDePagoNoDisponibleException(String referencia, Throwable causa) {
        this(referencia, Motivo.CAIDA, causa);
    }

    public PasarelaDePagoNoDisponibleException(String referencia, Motivo motivo, Throwable causa) {
        super("La pasarela de pago no respondio para la referencia " + referencia + " (" + motivo + ")", causa);
        this.motivo = motivo;
    }

    public Motivo motivo() {
        return motivo;
    }
}
