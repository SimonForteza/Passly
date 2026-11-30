package com.passly.facturacion.dto;

/**
 * Estado de la factura de una orden, tal como lo ve su comprador (DEF-019).
 *
 * <p>Lo que devolvio AFIP por SOAP llega mapeado a un estado de negocio y nunca crudo: una
 * respuesta valida es {@code AUTORIZADA} con su CAE; un Fault de negocio es {@code RECHAZADA} con
 * un motivo apto para mostrar ("CUIT invalido"), no el {@code faultstring}; mientras AFIP no
 * contesta o falla tecnicamente, la factura sigue {@code PENDIENTE} y la cola la reintenta.
 *
 * @param cae           solo con {@code AUTORIZADA}
 * @param motivoRechazo solo con {@code RECHAZADA}
 */
public record FacturaDTO(Long idOrden, Estado estado, String cae, String motivoRechazo) {

    public enum Estado { PENDIENTE, AUTORIZADA, RECHAZADA }
}
