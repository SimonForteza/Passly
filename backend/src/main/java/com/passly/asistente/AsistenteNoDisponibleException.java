package com.passly.asistente;

/**
 * El asistente de IA no pudo dar una sugerencia: el proveedor no esta configurado, no respondio a
 * tiempo, fallo, o devolvio algo que no pasa los controles. Se responde 503 con un mensaje para la
 * persona; el motivo tecnico queda solo en el log (sin el contenido).
 */
public class AsistenteNoDisponibleException extends RuntimeException {

    public static final String MENSAJE_PARA_LA_PERSONA =
            "El asistente de IA no está disponible en este momento. "
                    + "Podés escribir la descripción vos y guardar el evento igual.";

    private final String motivo;

    public AsistenteNoDisponibleException(String motivo) {
        super(MENSAJE_PARA_LA_PERSONA);
        this.motivo = motivo;
    }

    public AsistenteNoDisponibleException(String motivo, Throwable causa) {
        super(MENSAJE_PARA_LA_PERSONA, causa);
        this.motivo = motivo;
    }

    /** Motivo tecnico, para el log. Nunca incluye el texto que genero el modelo. */
    public String getMotivo() {
        return motivo;
    }
}
