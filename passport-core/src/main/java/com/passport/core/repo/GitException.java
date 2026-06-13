package com.passport.core.repo;

/** Error en una operación git (clone/pull/commit/push). */
public class GitException extends Exception {
    private static final long serialVersionUID = 1L;

    public GitException(String message) {
        super(message);
    }

    public GitException(String message, Throwable cause) {
        super(message, cause);
    }
}
