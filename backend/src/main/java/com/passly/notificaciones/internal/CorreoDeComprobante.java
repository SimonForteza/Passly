package com.passly.notificaciones.internal;

import com.passly.facturacion.FacturaAutorizada;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Base64;

@Component
class CorreoDeComprobante {
    private final CorreoRepository correos;
    CorreoDeComprobante(CorreoRepository correos) {
        this.correos = correos;
    }

    // La autorización y el correo pendiente quedan en la misma transacción. SMTP corre aparte.
    @EventListener
    public void encolar(FacturaAutorizada factura) {
        String destinatario = factura.email();
        if (destinatario == null || destinatario.isBlank()) {
            return; // Mensajes históricos sin datos de contacto.
        }
        var correo = new Correo(destinatario, "Tu comprobante de Passly · orden " + factura.orden(),
                "Adjuntamos el comprobante de demostración de tu compra. No tiene validez fiscal.");
        correo.adjuntar("comprobante-demo-orden-" + factura.orden() + ".pdf", "application/pdf",
                Base64.getEncoder().encodeToString(ComprobanteDemoPdf.generar(factura)));
        correos.save(correo);
    }
}
