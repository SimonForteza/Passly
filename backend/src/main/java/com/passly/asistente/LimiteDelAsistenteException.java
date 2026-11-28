package com.passly.asistente;

/** El usuario pidio demasiadas sugerencias seguidas (limite del gateway de IA). Se responde 429. */
public class LimiteDelAsistenteException extends RuntimeException {

    public LimiteDelAsistenteException() {
        super("Pediste varias sugerencias seguidas. Esperá un minuto y probá de nuevo.");
    }
}
