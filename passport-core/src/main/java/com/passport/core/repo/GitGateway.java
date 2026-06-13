package com.passport.core.repo;

import java.nio.file.Path;

/**
 * Acceso al repo de sync abstraído del backend git concreto. El núcleo trabaja
 * contra esta interfaz; la Fase 1 la implementa con JGit y la app Android podrá
 * reutilizar la misma implementación o sustituirla.
 *
 * <p>Contrato de orden (§7 del doc): {@link #update()} trae lo último ANTES de
 * resolver/escribir; {@link #commitAllAndPush(String)} publica al final.
 */
public interface GitGateway {

    /** Carpeta de trabajo local (checkout) donde están {@code data/} y {@code notes/}. */
    Path workTree();

    /** Clona la primera vez o hace pull (ff-only) para tener la última versión. */
    void update() throws GitException;

    /** {@code add -A && commit && push}. Reintenta con pull si el push es rechazado. */
    void commitAllAndPush(String message) throws GitException;
}
