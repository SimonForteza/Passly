package com.passly.asistente;

import com.passly.asistente.dto.DescripcionSugeridaDTO;
import com.passly.asistente.dto.SugerirDescripcionRequest;

/**
 * Contrato del asistente de IA (PAS-57).
 *
 * <p>Toda falla del modelo (sin API key configurada, caido, lento o con una respuesta que no pasa
 * los controles) se traduce en {@link AsistenteNoDisponibleException}: para el organizador el
 * resultado es el mismo, escribe la descripcion a mano y el evento se guarda igual.
 */
public interface AsistenteService {

    /**
     * Propone una descripcion para el evento. No guarda nada.
     *
     * @param idUsuario quien la pide; el gateway lo usa para el limite de uso por usuario
     * @throws AsistenteNoDisponibleException si el modelo no respondio o su respuesta no es valida
     * @throws LimiteDelAsistenteException si el usuario supero el limite de pedidos por minuto
     */
    DescripcionSugeridaDTO sugerirDescripcion(SugerirDescripcionRequest solicitud, Long idUsuario);
}
