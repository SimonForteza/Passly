package com.passly.notificaciones.internal;

import com.passly.notificaciones.CorreoService;
import com.passly.usuarios.VerificacionSolicitada;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class CorreoDeVerificacion {
    private final CorreoService correos;
    private final String origen;
    CorreoDeVerificacion(CorreoService correos, @Value("${passly.web.origen}") String origen) {
        this.correos = correos;
        this.origen = origen.replaceAll("/+$", "");
    }
    @EventListener
    public void encolar(VerificacionSolicitada evento) {
        correos.encolar(evento.email(), "Confirmá tu email en Passly",
                "Confirmá tu email desde este enlace (válido por 24 horas): " + origen + "/verificar-email#" + evento.token());
    }
}
