package com.passly.facturacion.internal.web;

import com.passly.facturacion.FacturacionService;
import com.passly.facturacion.dto.FacturaDTO;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * El comprador consulta la factura de su orden (DEF-019). Cierra el recorrido del SOAP hasta el
 * usuario: lo que AFIP respondio (CAE, rechazo fiscal o nada todavia) se ve en el detalle de la
 * orden, mapeado a un estado y sin el Fault crudo.
 *
 * <p>Solo lectura: la facturacion sigue siendo asincronica (la orden se confirma sin esperar a
 * AFIP, ADR-008). Sin dependencia nueva entre modulos: Facturacion ya guarda el comprador.
 */
@RestController
class FacturaController {

    private final FacturacionService facturacion;

    FacturaController(FacturacionService facturacion) {
        this.facturacion = facturacion;
    }

    @GetMapping("/api/facturas/ordenes/{idOrden}")
    FacturaDTO consultar(@PathVariable("idOrden") Long idOrden, Authentication authentication) {
        return facturacion.consultarFacturaDeOrden(idOrden, Long.valueOf(authentication.getName()));
    }
}
