package com.passport.bot.auth;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * Implementa el <b>GitHub OAuth Device Flow</b>: el usuario autoriza la app en el
 * navegador introduciendo un código corto, sin crear ni pegar tokens a mano.
 *
 * <p>Docs: https://docs.github.com/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps#device-flow
 *
 * <p>El {@code client_id} es público (identifica a la OAuth App, no es un secreto) y el
 * Device Flow NO usa client_secret, así que se puede incrustar en clientes.
 */
public final class GitHubDeviceAuth {

    private static final String DEVICE_CODE_URL = "https://github.com/login/device/code";
    private static final String TOKEN_URL = "https://github.com/login/oauth/access_token";
    private static final String GRANT_TYPE = "urn:ietf:params:oauth:grant-type:device_code";

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final String clientId;
    private final String scope;

    /**
     * @param clientId client_id de la OAuth App de GitHub.
     * @param scope    permisos solicitados (p. ej. {@code "repo"} para repos privados).
     */
    public GitHubDeviceAuth(String clientId, String scope) {
        this.clientId = clientId;
        this.scope = scope;
    }

    /** Datos que el usuario necesita ver para autorizar. */
    public record DeviceCode(String deviceCode, String userCode, String verificationUri,
                             int intervalSeconds, int expiresInSeconds) {
    }

    /** Paso 1: pedir a GitHub un código de dispositivo. */
    public DeviceCode requestDeviceCode() throws AuthException {
        JsonObject o = postForm(DEVICE_CODE_URL, Map.of(
                "client_id", clientId,
                "scope", scope));
        if (!o.has("device_code")) {
            throw new AuthException("GitHub no devolvió device_code (¿client_id correcto y Device Flow activado?)");
        }
        return new DeviceCode(
                o.get("device_code").getAsString(),
                o.get("user_code").getAsString(),
                o.get("verification_uri").getAsString(),
                o.has("interval") ? o.get("interval").getAsInt() : 5,
                o.has("expires_in") ? o.get("expires_in").getAsInt() : 900);
    }

    /**
     * Paso 2: sondear hasta que el usuario autorice (bloqueante). Respeta el intervalo
     * y maneja {@code authorization_pending} y {@code slow_down}.
     *
     * @return el access token.
     */
    public String pollForAccessToken(DeviceCode code) throws AuthException {
        int interval = Math.max(1, code.intervalSeconds());
        long deadline = monotonicSeconds() + code.expiresInSeconds();
        while (monotonicSeconds() < deadline) {
            sleep(interval);
            JsonObject o = postForm(TOKEN_URL, Map.of(
                    "client_id", clientId,
                    "device_code", code.deviceCode(),
                    "grant_type", GRANT_TYPE));

            if (o.has("access_token")) {
                return o.get("access_token").getAsString();
            }
            String error = o.has("error") ? o.get("error").getAsString() : "unknown_error";
            switch (error) {
                case "authorization_pending" -> { /* el usuario aún no ha autorizado: seguir */ }
                case "slow_down" -> interval += 5;
                case "expired_token" -> throw new AuthException("El código expiró. Reinicia la autorización.");
                case "access_denied" -> throw new AuthException("Autorización denegada por el usuario.");
                default -> throw new AuthException("Error de GitHub al obtener el token: " + error);
            }
        }
        throw new AuthException("Se agotó el tiempo de autorización.");
    }

    private JsonObject postForm(String url, Map<String, String> form) throws AuthException {
        String body = urlEncode(form);
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() / 100 != 2) {
                throw new AuthException("GitHub respondió " + resp.statusCode());
            }
            return JsonParser.parseString(resp.body()).getAsJsonObject();
        } catch (AuthException e) {
            throw e;
        } catch (Exception e) {
            throw new AuthException("No se pudo contactar con GitHub", e);
        }
    }

    private static String urlEncode(Map<String, String> form) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : form.entrySet()) {
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8))
                    .append('=')
                    .append(URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    private static long monotonicSeconds() {
        return System.nanoTime() / 1_000_000_000L;
    }

    private static void sleep(int seconds) throws AuthException {
        try {
            Thread.sleep(seconds * 1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AuthException("Autorización interrumpida");
        }
    }
}
