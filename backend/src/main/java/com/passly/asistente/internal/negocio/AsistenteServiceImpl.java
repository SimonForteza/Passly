package com.passly.asistente.internal.negocio;

import com.passly.asistente.AsistenteNoDisponibleException;
import com.passly.asistente.AsistenteService;
import com.passly.asistente.dto.DescripcionSugeridaDTO;
import com.passly.asistente.dto.SugerirDescripcionRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;

/**
 * Pide la descripcion al modelo y controla la respuesta antes de devolverla (PAS-57).
 *
 * <p>Sin {@code @Transactional}: no toca la base, y una llamada a un sistema externo lento no
 * tiene por que sostener una conexion abierta (mismo criterio que el cobro en Ventas, CLAUDE.md
 * 4.11).
 */
@Service
class AsistenteServiceImpl implements AsistenteService {

    private static final Logger log = LoggerFactory.getLogger(AsistenteServiceImpl.class);

    private final ModeloDeLenguaje modelo;

    AsistenteServiceImpl(ModeloDeLenguaje modelo) {
        this.modelo = modelo;
    }

    @Override
    public DescripcionSugeridaDTO sugerirDescripcion(SugerirDescripcionRequest solicitud, Long idUsuario) {
        var datos = new ModeloDeLenguaje.DatosParaElModelo(
                solicitud.nombre().strip(),
                vacioSiNulo(solicitud.lugar()),
                fechaComoTexto(solicitud.fechaHora()),
                vacioSiNulo(solicitud.notas()));
        try {
            String descripcion = ValidadorDeDescripcion.validar(modelo.redactarDescripcion(datos, idUsuario));
            return new DescripcionSugeridaDTO(descripcion);
        } catch (AsistenteNoDisponibleException e) {
            // Solo el motivo: nunca los datos del formulario ni el texto del modelo.
            log.warn("Asistente de IA sin sugerencia para el usuario {}: {}", idUsuario, e.getMotivo());
            throw e;
        }
    }

    private static String vacioSiNulo(String valor) {
        return valor == null ? "" : valor.strip();
    }

    private static String fechaComoTexto(OffsetDateTime fechaHora) {
        return fechaHora == null ? "" : fechaHora.toString();
    }
}
