package com.passport.bot.auth;

import com.sun.jna.platform.win32.Crypt32Util;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Optional;

/**
 * Almacén persistente para Windows: cifra el token con **DPAPI** (CryptProtectData)
 * ligado a la cuenta del usuario, y lo guarda en {@code %LOCALAPPDATA%\PassPort}.
 * Solo ese usuario en esa máquina puede descifrarlo; en disco está cifrado, no en claro.
 *
 * <p>Se apoya en {@code jna-platform} ({@link Crypt32Util}), librería estándar; no es
 * criptografía casera (§8: usar librerías estándar).
 */
public final class DpapiTokenStore implements TokenStore {

    private final Path file;

    public DpapiTokenStore() {
        String base = System.getenv("LOCALAPPDATA");
        if (base == null || base.isBlank()) {
            base = System.getProperty("user.home");
        }
        this.file = Path.of(base, "PassPort", "github_token.dpapi");
    }

    @Override
    public Optional<String> load() {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            byte[] encrypted = Base64.getDecoder().decode(Files.readString(file, StandardCharsets.UTF_8).trim());
            byte[] plain = Crypt32Util.cryptUnprotectData(encrypted);
            return Optional.of(new String(plain, StandardCharsets.UTF_8));
        } catch (Exception e) {
            // Token corrupto o de otra cuenta: tratar como ausente y reautenticar.
            return Optional.empty();
        }
    }

    @Override
    public void save(String token) {
        try {
            byte[] encrypted = Crypt32Util.cryptProtectData(token.getBytes(StandardCharsets.UTF_8));
            Files.createDirectories(file.getParent());
            Files.writeString(file, Base64.getEncoder().encodeToString(encrypted), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el token cifrado", e);
        }
    }

    @Override
    public void clear() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo borrar el token", e);
        }
    }

    /** Almacén persistente adecuado al SO actual (DPAPI en Windows, memoria en el resto). */
    public static TokenStore forCurrentOs() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            return new DpapiTokenStore();
        }
        System.err.println("Aviso: sin almacén seguro en este SO; el token no se persistirá entre arranques.");
        return new InMemoryTokenStore();
    }
}
