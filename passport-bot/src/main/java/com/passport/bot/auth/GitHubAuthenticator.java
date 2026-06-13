package com.passport.bot.auth;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * Une el almacén de token y el Device Flow: devuelve un token usable, reutilizando el
 * guardado si existe o lanzando el login interactivo si no.
 */
public final class GitHubAuthenticator {

    private final TokenStore store;
    private final GitHubDeviceAuth deviceAuth;

    public GitHubAuthenticator(TokenStore store, GitHubDeviceAuth deviceAuth) {
        this.store = store;
        this.deviceAuth = deviceAuth;
    }

    /**
     * Devuelve un token válido. Si no hay uno guardado, ejecuta el Device Flow y muestra
     * al usuario el código vía {@code display} (consola ahora; Telegram/app más adelante).
     *
     * @param display callback para enseñar el código y la URL de verificación.
     */
    public String ensureToken(Consumer<GitHubDeviceAuth.DeviceCode> display) throws AuthException {
        Optional<String> existing = store.load();
        if (existing.isPresent()) {
            return existing.get();
        }
        GitHubDeviceAuth.DeviceCode code = deviceAuth.requestDeviceCode();
        display.accept(code);
        String token = deviceAuth.pollForAccessToken(code);
        store.save(token);
        return token;
    }

    /** Olvida el token guardado (forzará reautenticación la próxima vez). */
    public void signOut() {
        store.clear();
    }
}
