package com.passly.accesos;

import com.passly.accesos.dto.ValidacionDTO;
import com.passly.accesos.dto.ValidarEntradaRequest;

/**
 * Valida una entrada y audita el intento dentro de la misma transaccion del consumo.
 * La precarga anticipa el evento asociado al QR. Tickets controla el uso único.
 */
public interface AccesoService {
    ValidacionDTO validarEntrada(ValidarEntradaRequest solicitud, Long idValidador);
}
