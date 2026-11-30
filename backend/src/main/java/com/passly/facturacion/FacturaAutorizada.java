package com.passly.facturacion;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Datos confirmados para emitir el comprobante de demostración. */
public record FacturaAutorizada(Long orden, String email, BigDecimal total,
                               OffsetDateTime cobradaEn, String cae) {}
