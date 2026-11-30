package com.passly.notificaciones.internal;

import com.passly.notificaciones.CorreoService;
import com.passly.usuarios.VerificacionSolicitada;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class CorreoDeVerificacionTest {
    @Test
    void enviaAlEmailDelRegistroConTokenEnFragmento() {
        CorreoService correos = mock(CorreoService.class);
        new CorreoDeVerificacion(correos, "https://passly.example/")
                .encolar(new VerificacionSolicitada("ana@example.test", "token"));
        verify(correos).encolar(eq("ana@example.test"), anyString(),
                contains("https://passly.example/verificar-email#token"));
    }
}
