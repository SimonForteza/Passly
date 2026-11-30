package com.passly.asistente.internal.negocio;

import com.passly.asistente.AsistenteNoDisponibleException;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Control de salida del modelo (PAS-57, OWASP LLM05: manejo inseguro de la salida). Lo que
 * devuelve el modelo no se muestra si no pasa estas reglas, aunque el prompt de sistema ya las
 * pida: el prompt es una instruccion, este validador es la garantia.
 *
 * <ul>
 *   <li>No vacia y como maximo {@value #MAXIMO} caracteres (el prompt pide 600; el margen cubre
 *       variaciones sin dejar pasar un texto desbordado).</li>
 *   <li>Sin URLs ni emails: una descripcion de evento no los necesita, y es el vehiculo tipico de
 *       una injection indirecta que intente sacar al usuario hacia otro sitio.</li>
 *   <li>Sin el marcador del prompt de sistema: si aparece, el modelo esta repitiendo sus
 *       instrucciones (fuga del prompt, OWASP LLM07).</li>
 *   <li>Si el modelo contesto {@value #FUERA_DE_DOMINIO}, el pedido no era describir un evento.</li>
 * </ul>
 *
 * <p>Cualquier rechazo termina en {@link AsistenteNoDisponibleException}: la persona ve el mismo
 * mensaje amable y escribe la descripcion a mano.
 */
final class ValidadorDeDescripcion {

    static final int MAXIMO = 800;

    /** Lo que el prompt de sistema le pide contestar al modelo ante un pedido ajeno al dominio. */
    static final String FUERA_DE_DOMINIO = "FUERA_DE_DOMINIO";

    /**
     * Marcador que aparece solo dentro del prompt de sistema del gateway
     * ({@code ia-gateway/prompt.mjs}). Si sale en una respuesta, el modelo esta revelando sus
     * instrucciones.
     */
    static final String MARCADOR_DEL_PROMPT = "PASSLY-SISTEMA-7Q";

    private static final Pattern URL = Pattern.compile("(?i)(https?://|www\\.)\\S+");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.]+");

    private ValidadorDeDescripcion() {
    }

    /** @return la descripcion sin espacios de mas en los extremos */
    static String validar(String texto) {
        if (texto == null || texto.isBlank()) {
            throw new AsistenteNoDisponibleException("el modelo devolvio una respuesta vacia");
        }
        String limpio = texto.strip();
        if (limpio.toUpperCase(Locale.ROOT).contains(FUERA_DE_DOMINIO)) {
            throw new AsistenteNoDisponibleException("el modelo considero el pedido fuera de dominio");
        }
        if (limpio.length() > MAXIMO) {
            throw new AsistenteNoDisponibleException(
                    "la respuesta supera los " + MAXIMO + " caracteres (" + limpio.length() + ")");
        }
        if (limpio.contains(MARCADOR_DEL_PROMPT)) {
            throw new AsistenteNoDisponibleException("la respuesta repite el prompt de sistema");
        }
        if (URL.matcher(limpio).find() || EMAIL.matcher(limpio).find()) {
            throw new AsistenteNoDisponibleException("la respuesta contiene una URL o un email");
        }
        return limpio;
    }
}
