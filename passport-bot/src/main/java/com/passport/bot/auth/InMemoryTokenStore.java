package com.passport.bot.auth;

import java.util.Optional;

/**
 * Almacén volátil: el token vive solo en memoria mientras el proceso está vivo.
 * Fallback fuera de Windows; obliga a reautenticar en cada arranque (seguro pero
 * menos cómodo).
 */
public final class InMemoryTokenStore implements TokenStore {

    private volatile String token;

    @Override
    public Optional<String> load() {
        return Optional.ofNullable(token);
    }

    @Override
    public void save(String token) {
        this.token = token;
    }

    @Override
    public void clear() {
        this.token = null;
    }
}
