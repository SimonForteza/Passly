package com.passly.eventos;

/**
 * El {@code If-Match} de la edicion no coincide con la revision actual del evento (PAS-52):
 * alguien lo modifico despues de que el cliente lo leyo. Se mapea a <b>412 Precondition
 * Failed</b>: el cliente tiene que volver a leer el evento antes de guardar, en vez de pisar el
 * cambio ajeno sin enterarse.
 */
public class PrecondicionFallidaException extends RuntimeException {

    public PrecondicionFallidaException(Long idEvento, String revisionActual) {
        super("El evento " + idEvento + " cambió desde que lo abriste (revisión actual "
                + revisionActual + "). Recargalo y volvé a aplicar tus cambios.");
    }
}
