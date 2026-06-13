package com.passport.app.auth

/**
 * Almacén del token de GitHub. Mismo contrato que `com.passport.bot.auth.TokenStore` del bot,
 * pero definido aquí porque `:app` solo depende de `:passport-core` (no del bot desechable).
 *
 * El token es un SECRETO: la implementación lo guarda cifrado en reposo y nunca lo escribe en
 * logs ni en el repo.
 */
interface TokenStore {
    /** Token guardado, o `null` si no hay. */
    fun load(): String?

    /** Guarda el token (cifrado en reposo). */
    fun save(token: String)

    /** Borra el token (logout o si caduca/invalida). */
    fun clear()
}
