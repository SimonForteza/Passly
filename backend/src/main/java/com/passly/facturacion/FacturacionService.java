package com.passly.facturacion;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Registra una factura pendiente de AFIP. Una orden tiene a lo sumo una factura. */
public interface FacturacionService {

    /**
     * Estado de la factura de una orden de {@code idComprador} (DEF-019).
     *
     * @throws FacturaNoEncontradaException si no hay factura o la orden es de otro comprador
     */
    com.passly.facturacion.dto.FacturaDTO consultarFacturaDeOrden(Long idOrden, Long idComprador);

    void registrarOrdenPagada(Long idOrden, Long idComprador, BigDecimal total, OffsetDateTime cobradaEn);
    default void registrarOrdenPagada(Long idOrden,Long idComprador,BigDecimal total,
            OffsetDateTime cobradaEn,String compradorNombre,String compradorEmail) {
        registrarOrdenPagada(idOrden,idComprador,total,cobradaEn);
    }
}
