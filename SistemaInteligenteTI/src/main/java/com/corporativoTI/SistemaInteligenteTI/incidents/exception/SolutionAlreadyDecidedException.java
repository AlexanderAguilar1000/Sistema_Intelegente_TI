package com.corporativoTI.SistemaInteligenteTI.incidents.exception;

/** La solución ya fue aprobada o rechazada y no admite otra decisión (se traduce a 409). */
public class SolutionAlreadyDecidedException extends RuntimeException {

    public SolutionAlreadyDecidedException(Long id) {
        super("La solución del incidente " + id + " ya fue revisada y no admite otra decisión.");
    }
}
