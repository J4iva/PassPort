package com.passport.app.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Ejecuta el bucle del **Device Flow** de GitHub (antes inline en `SettingsScreen`): pide el
 * `device_code`/`user_code`, emite el código por [run]'s `onUserCode` (la UI lo copia al portapapeles
 * y abre el navegador) y hace polling del token respetando `interval`/`slow_down`/expiración.
 *
 * El token SOLO se entrega en [Result.Success]; nunca se renderiza ni se loguea. Llamar desde una
 * coroutine; [run] puede lanzar si falla la petición inicial del código (el llamante lo envuelve en
 * try/catch, como hace AJUSTES).
 */
class DeviceLoginRunner(private val auth: GitHubDeviceAuth) {

    sealed interface Result {
        data class Success(val token: String) : Result
        data class Failed(val reason: String) : Result
        data object Expired : Result
    }

    suspend fun run(
        onUserCode: (userCode: String, verificationUri: String) -> Unit,
        onWaiting: (String) -> Unit = {},
    ): Result {
        val dc = withContext(Dispatchers.IO) { auth.requestDeviceCode() }
        onUserCode(dc.userCode, dc.verificationUri)

        var interval = dc.intervalSeconds.coerceAtLeast(5)
        var elapsed = 0
        while (elapsed < dc.expiresInSeconds) {
            delay(interval * 1000L)
            elapsed += interval
            val r = try {
                withContext(Dispatchers.IO) { auth.pollOnce(dc.deviceCode) }
            } catch (e: Exception) {
                // Fallo de red transitorio: NO abortar; reintentar al siguiente intervalo.
                onWaiting("Esperando autorización… (red inestable, reintentando)")
                continue
            }
            when (r) {
                is GitHubDeviceAuth.PollResult.Success -> return Result.Success(r.token)
                GitHubDeviceAuth.PollResult.Pending -> { /* seguir esperando */ }
                is GitHubDeviceAuth.PollResult.SlowDown ->
                    interval = r.newIntervalSeconds.coerceAtLeast(interval + 5)
                is GitHubDeviceAuth.PollResult.Failed -> return Result.Failed(r.error)
            }
        }
        return Result.Expired
    }
}
