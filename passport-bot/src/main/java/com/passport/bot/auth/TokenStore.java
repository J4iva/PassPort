package com.passport.bot.auth;

import java.util.Optional;

/**
 * Almacén del token de acceso de GitHub. Abstrae el backend seguro del sistema para
 * que el resto del código no dependa de la plataforma: hoy DPAPI en Windows, mañana
 * Android Keystore en la app móvil.
 *
 * <p>Seguridad (§8.5): el token NUNCA se guarda en claro ni en el repo.
 */
public interface TokenStore {

    /** Devuelve el token guardado, si lo hay. */
    Optional<String> load();

    /** Guarda (cifrado en reposo) el token. */
    void save(String token);

    /** Borra el token guardado (p. ej. al cerrar sesión o si caduca). */
    void clear();
}
