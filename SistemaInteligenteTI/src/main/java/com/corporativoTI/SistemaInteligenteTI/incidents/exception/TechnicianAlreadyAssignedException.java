package com.corporativoTI.SistemaInteligenteTI.incidents.exception;

/** El técnico elegido ya es el responsable del incidente (se traduce a 409). */
public class TechnicianAlreadyAssignedException extends RuntimeException {

    public TechnicianAlreadyAssignedException(Long incidentId) {
        super("El técnico elegido ya es el responsable del incidente " + incidentId + ".");
    }
}
