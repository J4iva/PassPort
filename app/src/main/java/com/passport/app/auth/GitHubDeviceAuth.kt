package com.passport.app.auth

import com.google.gson.JsonParser
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * GitHub OAuth **Device Flow** para Android (con OkHttp; el del bot usa `java.net.http`, que no
 * existe en Android). El `client_id` es PÚBLICO (no hay `client_secret` en device flow), así que es
 * seguro en una app cliente. Flujo: pedir `device_code`/`user_code` → el usuario mete el código en
 * el navegador → polling del token.
 *
 * Todas las llamadas son de red: hay que invocarlas FUERA del hilo de UI (coroutine IO).
 */
class GitHubDeviceAuth(
    private val clientId: String,
    private val scope: String = "repo",
) {
    private val http = OkHttpClient()

    data class DeviceCode(
        val deviceCode: String,
        val userCode: String,
        val verificationUri: String,
        val intervalSeconds: Int,
        val expiresInSeconds: Int,
    )

    /** Resultado de un poll del token. */
    sealed interface PollResult {
        data class Success(val token: String) : PollResult
        data object Pending : PollResult
        data class SlowDown(val newIntervalSeconds: Int) : PollResult
        data class Failed(val error: String) : PollResult
    }

    /** Paso 1: pide el código de dispositivo y el que ve el usuario. */
    fun requestDeviceCode(): DeviceCode {
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("scope", scope)
            .build()
        val request = Request.Builder()
            .url("https://github.com/login/device/code")
            .header("Accept", "application/json")
            .post(body)
            .build()
        http.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IOException("device/code HTTP " + resp.code)
            val o = JsonParser.parseString(text).asJsonObject
            return DeviceCode(
                deviceCode = o.get("device_code").asString,
                userCode = o.get("user_code").asString,
                verificationUri = o.get("verification_uri").asString,
                intervalSeconds = o.get("interval").asInt,
                expiresInSeconds = o.get("expires_in").asInt,
            )
        }
    }

    /** Paso 3: un poll del token. Respeta `intervalSeconds`/`slow_down` desde quien lo llama. */
    fun pollOnce(deviceCode: String): PollResult {
        val body = FormBody.Builder()
            .add("client_id", clientId)
            .add("device_code", deviceCode)
            .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
            .build()
        val request = Request.Builder()
            .url("https://github.com/login/oauth/access_token")
            .header("Accept", "application/json")
            .post(body)
            .build()
        http.newCall(request).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            val o = JsonParser.parseString(text).asJsonObject
            if (o.has("access_token")) {
                return PollResult.Success(o.get("access_token").asString)
            }
            return when (o.get("error")?.asString) {
                "authorization_pending" -> PollResult.Pending
                "slow_down" -> PollResult.SlowDown(o.get("interval")?.asInt ?: (intervalFallback))
                else -> PollResult.Failed(o.get("error")?.asString ?: "error desconocido")
            }
        }
    }

    private val intervalFallback get() = 10
}
