package com.passport.core.stt;

/** El motor de STT no pudo producir una transcripción utilizable. */
public class TranscriptionException extends Exception {
    private static final long serialVersionUID = 1L;

    public TranscriptionException(String message) {
        super(message);
    }

    public TranscriptionException(String message, Throwable cause) {
        super(message, cause);
    }
}
