package com.passly.facturacion.internal.negocio;

import java.math.BigDecimal;

/** Puerto de autorización fiscal de una orden pagada. */
public interface ClienteAfip {
    String solicitarFacturacion(Long idOrden, BigDecimal total);

    /**
     * AFIP no respondio a tiempo, esta caida o el circuit breaker esta abierto (PAS-52). Es una
     * falla tecnica: la transaccion de la factura se revierte y la cola reintenta el mensaje
     * (3 entregas, despues DLQ). La compra ya esta confirmada, asi que el comprador no se entera.
     */
    final class NoDisponible extends RuntimeException {
        public NoDisponible(String mensaje, Throwable causa) {
            super(mensaje, causa);
        }
    }

    /** Rechazo fiscal definitivo, con un mensaje apto para persistir. */
    final class Rechazo extends RuntimeException {
        public Rechazo(String mensaje) {
            super(mensaje);
        }
    }
}
