package com.corporativoTI.SistemaInteligenteTI.users.exception;

/** El nombre completo contiene números o caracteres no permitidos (RF-2). */
public class InvalidFullNameException extends RuntimeException {

    public InvalidFullNameException() {
        super("El nombre completo solo puede contener letras, espacios, apóstrofes y guiones.");
    }
}
