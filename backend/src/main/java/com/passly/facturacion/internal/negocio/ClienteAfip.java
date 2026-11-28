package com.passly.facturacion.internal.negocio;

import java.math.BigDecimal;

/** Puerto de autorización fiscal de una orden pagada. */
public interface ClienteAfip {
    String solicitarFacturacion(Long idOrden, BigDecimal total);

    /** Rechazo fiscal definitivo, con un mensaje apto para persistir. */
    final class Rechazo extends RuntimeException {
        public Rechazo(String mensaje) {
            super(mensaje);
        }
    }
}
