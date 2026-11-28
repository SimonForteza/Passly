package com.passly.asistente.internal.negocio;

/**
 * Port hacia el modelo de lenguaje (PAS-57). Mismo patron que {@code PasarelaDePago} en Ventas
 * (ADR-004): la logica del asistente no sabe si del otro lado hay un gateway HTTP, un proveedor
 * u otro, ni con que protocolo se habla.
 *
 * <p>Implementacion: {@link GatewayDeIa}, que le habla por HTTP al servicio {@code ia-gateway}.
 */
interface ModeloDeLenguaje {

    /**
     * Pide una descripcion para el evento.
     *
     * @return el texto tal cual lo devolvio el modelo; lo valida {@link ValidadorDeDescripcion}
     * @throws com.passly.asistente.AsistenteNoDisponibleException si no hubo respuesta a tiempo
     * @throws com.passly.asistente.LimiteDelAsistenteException si el gateway corto por limite de uso
     */
    String redactarDescripcion(DatosParaElModelo datos, Long idUsuario);

    /**
     * Lo unico que viaja al modelo: los datos del formulario. Ni ids, ni emails, ni nada que el
     * organizador no haya escrito.
     */
    record DatosParaElModelo(String nombre, String lugar, String fechaHora, String notas) {
    }
}
