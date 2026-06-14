package com.passport.app.git

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Cliente mínimo de los endpoints de GitHub a **nivel de cuenta** (`/user/repos`), separado de
 * [GitHubRestClient] porque aquél cuelga de `repos/{owner}/{repo}` y aquí aún no hay repo elegido.
 * Lo usa el WELCOME para listar los repos del usuario y crear uno nuevo.
 *
 * Bloqueante: llamar siempre desde un hilo de IO. El token va como `Authorization: Bearer` por
 * HTTPS; nunca se escribe en logs ni se incluye en mensajes de error.
 */
class GitHubAccountClient(private val token: String) {
    private val http = OkHttpClient()
    private val json = "application/json".toMediaType()

    data class RepoInfo(
        val fullName: String,      // owner/repo
        val owner: String,
        val name: String,
        val isPrivate: Boolean,
        val defaultBranch: String,
    )

    /**
     * Lista los repos del usuario (los más recientes primero), incluyendo aquellos en los que
     * colabora o de sus organizaciones. Una sola página de 100 (suficiente para un selector; no se
     * sigue la cabecera `Link`).
     */
    fun listRepos(): List<RepoInfo> {
        val url = "https://api.github.com/user/repos" +
            "?per_page=100&sort=updated&affiliation=owner,collaborator,organization_member"
        return getArray(url).map { it.asJsonObject }.map(::toRepoInfo)
    }

    /**
     * Crea un repo del usuario. `auto_init=true` lo deja con un commit inicial y rama por defecto
     * (evita el estado "repo vacío" en [GitHubRestClient.branchHead]/`commits`). Lanza [IOException]
     * en error (p. ej. 422 si el nombre ya existe); el llamante lo traduce a un mensaje amable.
     */
    fun createRepo(name: String, isPrivate: Boolean = true): RepoInfo {
        val body = JsonObject().apply {
            addProperty("name", name)
            addProperty("private", isPrivate)
            addProperty("auto_init", true)
        }
        return toRepoInfo(post("https://api.github.com/user/repos", body))
    }

    private fun toRepoInfo(o: JsonObject) = RepoInfo(
        fullName = o.get("full_name").asString,
        owner = o.getAsJsonObject("owner").get("login").asString,
        name = o.get("name").asString,
        isPrivate = o.get("private")?.asBoolean ?: true,
        defaultBranch = o.get("default_branch")?.asString.orEmpty().ifBlank { "main" },
    )

    // --- helpers HTTP (mismo patrón que GitHubRestClient) ---
    private fun authed(b: Request.Builder) = b
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")

    private fun getArray(url: String): JsonArray {
        http.newCall(authed(Request.Builder().url(url)).get().build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("GET ${redact(url)} -> ${r.code}")
            return JsonParser.parseString(text).asJsonArray
        }
    }

    private fun post(url: String, body: JsonObject): JsonObject {
        http.newCall(authed(Request.Builder().url(url)).post(body.toString().toRequestBody(json)).build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("POST ${redact(url)} -> ${r.code}")
            return JsonParser.parseString(text).asJsonObject
        }
    }

    /** Quita el prefijo del API para no exponer detalles innecesarios en errores. */
    private fun redact(url: String) = url.removePrefix("https://api.github.com/")
}
