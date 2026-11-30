package com.passly.seguridad.internal;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ajustes del contrato OpenAPI que springdoc genera desde los controllers (pruebas de contrato,
 * eje B). Schemathesis valida cada respuesta real contra este documento: lo que dice tiene que ser
 * cierto, ni mas estricto ni mas laxo que la API.
 *
 * <ul>
 *   <li><b>Campos opcionales admiten {@code null}</b> (DEF-017). Los DTO de respuesta son records:
 *   springdoc los declaraba {@code "type": "string"} aunque la API devuelva {@code null} (una
 *   productora sin CUIT, un evento sin portada, una validacion invalida sin ticket). Lo que no
 *   figura en {@code required} puede venir nulo.</li>
 *   <li><b>Todo error es un ProblemDetail</b> (RFC 9457). Cada operacion declara una respuesta
 *   {@code default} con ese esquema y {@code application/problem+json}: asi Schemathesis tambien
 *   verifica el formato de los errores, no solo el de los 200.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
class ContratoOpenApi {

    static final String PROBLEMA = "ProblemDetail";

    @Bean
    OpenApiCustomizer contratoDePassly() {
        return openApi -> {
            Components componentes = openApi.getComponents() == null ? new Components() : openApi.getComponents();
            openApi.setComponents(componentes);
            Map<String, Schema> esquemas = componentes.getSchemas() == null
                    ? new LinkedHashMap<>() : componentes.getSchemas();
            componentes.setSchemas(esquemas);

            esquemas.values().forEach(ContratoOpenApi::opcionalesAdmitenNulo);
            esquemas.put(PROBLEMA, problemDetail());

            ApiResponse error = new ApiResponse()
                    .description("Error en formato Problem Details (RFC 9457)")
                    .content(new Content().addMediaType("application/problem+json",
                            new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + PROBLEMA))));
            if (openApi.getPaths() != null) {
                openApi.getPaths().values().forEach(ruta -> ruta.readOperations()
                        .forEach(operacion -> operacion.getResponses().addApiResponse("default", error)));
            }
        };
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void opcionalesAdmitenNulo(Schema esquema) {
        Map<String, Schema> propiedades = esquema.getProperties();
        if (propiedades == null) {
            return;
        }
        List<String> requeridas = esquema.getRequired() == null ? List.of() : esquema.getRequired();
        propiedades.replaceAll((nombre, propiedad) -> {
            if (requeridas.contains(nombre)) {
                return propiedad;
            }
            if (propiedad.get$ref() != null) {
                // Un $ref no puede sumar "null" a su tipo: se ofrece la referencia o null.
                return new Schema<>().anyOf(List.of(propiedad, new Schema<>().types(Set.of("null"))));
            }
            if (propiedad.getTypes() != null && !propiedad.getTypes().isEmpty()) {
                propiedad.addType("null");
            }
            return propiedad;
        });
    }

    @SuppressWarnings("rawtypes")
    private static Schema problemDetail() {
        Map<String, Schema> propiedades = new LinkedHashMap<>();
        propiedades.put("type", new Schema<>().types(Set.of("string")));
        propiedades.put("title", new Schema<>().types(Set.of("string")));
        propiedades.put("status", new Schema<>().types(Set.of("integer")));
        propiedades.put("detail", new Schema<>().types(Set.of("string", "null")));
        propiedades.put("instance", new Schema<>().types(Set.of("string", "null")));
        return new Schema<>()
                .types(Set.of("object"))
                .required(List.of("title", "status"))
                .properties(propiedades)
                .description("RFC 9457. Puede sumar propiedades propias (errores por campo, codigo, reintentarEnSegundos).");
    }
}
