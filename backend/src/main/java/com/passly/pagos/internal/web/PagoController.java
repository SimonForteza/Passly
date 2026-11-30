package com.passly.pagos.internal.web;

import com.passly.pagos.PagoService;
import com.passly.pagos.dto.ResultadoDeCobroDTO;
import com.passly.pagos.dto.ResultadoDeReversionDTO;
import com.passly.pagos.dto.SolicitudDeCobroDTO;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

/**
 * Traduce HTTP a llamadas sobre {@link PagoService}. Sin logica de dominio y sin conocer
 * entidades (CLAUDE.md 4.5).
 *
 * <p><b>Es temporal como puerta de entrada publica.</b> En la arquitectura objetivo,
 * {@code ServicioDeVentas} llama a {@link PagoService} en proceso, dentro de su propio flujo de
 * compra — no por HTTP. Este endpoint existe porque Ventas todavia no existe (CLAUDE.md 4.6) y el
 * criterio de aceptacion de PAS-7 pide poder probar el Adapter con curl. El dia que Ventas exista,
 * este controller puede dejar de ser necesario sin que {@link PagoService} cambie.
 *
 * <p><b>Solo ADMIN</b> (PAS-53). Antes alcanzaba con estar autenticado, y eso era BOLA y BFLA a la
 * vez: un comprador podia revertir el pago de cualquier otro recorriendo los ids, o cobrar sin
 * pasar por la compra. Las compras no usan este endpoint: Ventas llama a {@link PagoService} en
 * proceso.
 *
 * <p>Package-private: nada fuera de este paquete necesita nombrarla, Spring la registra igual
 * como bean {@code @RestController}.
 */
@RestController
@PreAuthorize("hasRole('ADMIN')")
class PagoController {

    private final PagoService pagoService;

    PagoController(PagoService pagoService) {
        this.pagoService = pagoService;
    }

    // 201 en el contrato OpenAPI (springdoc lo lee de aca); el ResponseEntity ya responde 201.
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    @PostMapping("/api/pagos")
    ResponseEntity<ResultadoDeCobroDTO> cobrar(@Valid @RequestBody SolicitudDeCobroDTO solicitud) {
        ResultadoDeCobroDTO resultado = pagoService.cobrar(solicitud);
        return ResponseEntity.status(HttpStatus.CREATED).body(resultado);
    }

    /** Mismo criterio que {@link #cobrar}: temporal, para poder probar la reversion con curl. */
    @PostMapping("/api/pagos/{idPago}/reversion")
    ResponseEntity<ResultadoDeReversionDTO> revertir(@PathVariable Long idPago) {
        return ResponseEntity.ok(pagoService.revertir(idPago));
    }
}
