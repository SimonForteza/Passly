package com.passly.asistente.internal.web;

import com.passly.asistente.AsistenteService;
import com.passly.asistente.dto.DescripcionSugeridaDTO;
import com.passly.asistente.dto.SugerirDescripcionRequest;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * API del asistente de IA (PAS-57). Solo organizadores: es una herramienta del backoffice, y
 * limitarla tambien acota quien puede gastar llamadas al proveedor. El rol global alcanza porque
 * el asistente no lee ni escribe ningun evento: solo redacta texto a partir de lo que se le manda.
 */
@RestController
@RequestMapping("/api/asistente")
class AsistenteController {

    private final AsistenteService asistente;

    AsistenteController(AsistenteService asistente) {
        this.asistente = asistente;
    }

    @PostMapping("/descripciones")
    @PreAuthorize("hasRole('ORGANIZADOR')")
    DescripcionSugeridaDTO sugerirDescripcion(
            @Valid @RequestBody SugerirDescripcionRequest solicitud,
            Authentication autenticacion
    ) {
        return asistente.sugerirDescripcion(solicitud, Long.valueOf(autenticacion.getName()));
    }
}
