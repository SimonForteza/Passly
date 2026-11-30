package com.passly.productoras;

/**
 * Ya existe una productora con ese CUIT. Mismo criterio que {@link NombreComercialYaRegistradoException}:
 * choca con un recurso existente, es <b>409 Conflict</b>.
 *
 * <p>DEF-016: hasta que Schemathesis lo encontro, el {@code unique} de la columna era el unico guard
 * y el alta respondia 500. El CUIT identifica fiscalmente a la productora: dos con el mismo CUIT
 * facturarian a nombre del mismo contribuyente.
 */
public class CuitYaRegistradoException extends RuntimeException {

    public CuitYaRegistradoException(String cuit) {
        super("Ya existe una productora registrada con el CUIT " + cuit);
    }
}
