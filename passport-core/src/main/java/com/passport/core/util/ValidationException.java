package com.passport.core.util;

/** Se lanza cuando un registro no cumple las reglas de formato de PASS antes de escribir. */
public class ValidationException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public ValidationException(String message) {
        super(message);
    }
}
