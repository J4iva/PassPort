package com.passport.core.intent;

/** El LLM no produjo una intención utilizable (JSON inválido, campos faltantes, etc.). */
public class IntentException extends Exception {
    private static final long serialVersionUID = 1L;

    public IntentException(String message) {
        super(message);
    }

    public IntentException(String message, Throwable cause) {
        super(message, cause);
    }
}
