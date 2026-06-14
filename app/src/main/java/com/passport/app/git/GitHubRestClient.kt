package com.passport.app.git

import android.util.Base64
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

/**
 * Cliente mínimo de la **GitHub Git Data API** (OkHttp + Gson). Permite construir un commit
 * atómico (varios ficheros) sin un working tree git real: blob → tree → commit → ref.
 *
 * Bloqueante: llamar siempre desde un hilo de IO. El token va como `Authorization: Bearer` por
 * HTTPS; nunca se escribe en logs.
 */
class GitHubRestClient(
    private val token: String,
    owner: String,
    repo: String,
) {
    private val http = OkHttpClient()
    private val repoBase = "https://api.github.com/repos/$owner/$repo"
    private val base = "$repoBase/git"
    private val json = "application/json".toMediaType()

    data class TreeEntry(val path: String, val mode: String, val type: String, val sha: String, val size: Long = 0L)

    /** Un commit tal cual lo expone la REST API (solo los campos que muestra el HISTORIAL). */
    data class CommitInfo(val sha: String, val message: String, val author: String, val dateIso: String)

    /**
     * Diagnóstico: `GET` al repo. Devuelve el código HTTP, los scopes REALES del token
     * (cabecera `X-OAuth-Scopes`) y, si hay acceso, si es privado y su rama por defecto.
     * No escribe nada. No expone el token.
     */
    fun probe(): String {
        http.newCall(authed(Request.Builder().url(repoBase)).get().build()).execute().use { r ->
            val scopes = r.header("X-OAuth-Scopes") ?: "(sin cabecera)"
            var extra = ""
            if (r.isSuccessful) {
                val o = JsonParser.parseString(r.body?.string().orEmpty()).asJsonObject
                extra = " private=" + (o.get("private")?.asBoolean ?: "?") +
                    " default_branch=" + (o.get("default_branch")?.asString ?: "?")
            }
            return "GET repo -> ${r.code}; scopes=[$scopes]$extra"
        }
    }

    /**
     * Lista los commits de [branch], más recientes primero, hasta [limit] (acotado a 1..100). Solo
     * lectura (`GET /repos/{owner}/{repo}/commits`). Devuelve lista vacía si el repo aún no tiene
     * commits (GitHub responde 409 "Git Repository is empty").
     */
    fun commits(branch: String, limit: Int = 30): List<CommitInfo> {
        val per = limit.coerceIn(1, 100)
        val b = java.net.URLEncoder.encode(branch, Charsets.UTF_8.name())
        val arr = getArray("$repoBase/commits?sha=$b&per_page=$per", emptyOn409 = true)
        return arr.map { it.asJsonObject }.map { o ->
            val c = o.getAsJsonObject("commit")
            val a = c.getAsJsonObject("author")
            CommitInfo(
                sha = o.get("sha").asString,
                message = c.get("message").asString,
                author = a?.get("name")?.asString ?: "?",
                dateIso = a?.get("date")?.asString.orEmpty(),
            )
        }
    }

    /** (commitSha, treeSha) del HEAD de la rama, o `null` si la rama no existe (repo vacío). */
    fun branchHead(branch: String): Pair<String, String>? {
        val ref = get("$base/ref/heads/$branch", allow404 = true) ?: return null
        val commitSha = ref.getAsJsonObject("object").get("sha").asString
        val commit = get("$base/commits/$commitSha")!!
        val treeSha = commit.getAsJsonObject("tree").get("sha").asString
        return commitSha to treeSha
    }

    /** Lista (recursiva) los blobs del tree. */
    fun treeBlobs(treeSha: String): List<TreeEntry> {
        val o = get("$base/trees/$treeSha?recursive=1")!!
        val arr = o.getAsJsonArray("tree") ?: JsonArray()
        return arr.map { it.asJsonObject }
            .filter { it.get("type").asString == "blob" }
            // `size` lo expone la Git Trees API para los blobs: permite rechazar blobs enormes ANTES
            // de descargarlos (defensa frente a DoS por disco en la materialización del árbol).
            .map { TreeEntry(it.get("path").asString, it.get("mode").asString, "blob", it.get("sha").asString, it.get("size")?.asLong ?: 0L) }
    }

    fun blobContent(blobSha: String): ByteArray {
        val o = get("$base/blobs/$blobSha")!!
        val content = o.get("content").asString
        return if (o.get("encoding").asString == "base64") Base64.decode(content, Base64.DEFAULT)
        else content.toByteArray(Charsets.UTF_8)
    }

    fun createBlob(content: ByteArray): String {
        val body = JsonObject().apply {
            addProperty("content", Base64.encodeToString(content, Base64.NO_WRAP))
            addProperty("encoding", "base64")
        }
        return post("$base/blobs", body).get("sha").asString
    }

    fun createTree(baseTree: String?, entries: List<TreeEntry>): String {
        val arr = JsonArray()
        for (e in entries) {
            arr.add(JsonObject().apply {
                addProperty("path", e.path)
                addProperty("mode", e.mode)
                addProperty("type", e.type)
                addProperty("sha", e.sha)
            })
        }
        val body = JsonObject().apply {
            if (baseTree != null) addProperty("base_tree", baseTree)
            add("tree", arr)
        }
        return post("$base/trees", body).get("sha").asString
    }

    fun createCommit(message: String, treeSha: String, parents: List<String>, name: String, email: String): String {
        val body = JsonObject().apply {
            addProperty("message", message)
            addProperty("tree", treeSha)
            add("parents", JsonArray().apply { parents.forEach { add(it) } })
            add("author", JsonObject().apply { addProperty("name", name); addProperty("email", email) })
        }
        return post("$base/commits", body).get("sha").asString
    }

    fun createRef(branch: String, commitSha: String) {
        post("$base/refs", JsonObject().apply {
            addProperty("ref", "refs/heads/$branch")
            addProperty("sha", commitSha)
        })
    }

    /** `true` si avanzó la rama; `false` si GitHub lo rechazó por no ser fast-forward (422). */
    fun updateRef(branch: String, commitSha: String): Boolean =
        patch("$base/refs/heads/$branch", JsonObject().apply {
            addProperty("sha", commitSha)
            addProperty("force", false)
        })

    // --- helpers HTTP ---
    private fun authed(b: Request.Builder) = b
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")

    private fun get(url: String, allow404: Boolean = false): JsonObject? {
        http.newCall(authed(Request.Builder().url(url)).get().build()).execute().use { r ->
            if (allow404 && r.code == 404) return null
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("GET ${redact(url)} -> ${r.code}")
            return JsonParser.parseString(text).asJsonObject
        }
    }

    private fun getArray(url: String, emptyOn409: Boolean = false): JsonArray {
        http.newCall(authed(Request.Builder().url(url)).get().build()).execute().use { r ->
            if (emptyOn409 && r.code == 409) return JsonArray() // repo sin commits todavía
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("GET ${redact(url)} -> ${r.code}")
            return JsonParser.parseString(text).asJsonArray
        }
    }

    private fun post(url: String, body: JsonObject): JsonObject {
        http.newCall(authed(Request.Builder().url(url)).post(body.toString().toRequestBody(json)).build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("POST ${redact(url)} -> ${r.code}: ${text.take(180)}")
            return JsonParser.parseString(text).asJsonObject
        }
    }

    private fun patch(url: String, body: JsonObject): Boolean {
        http.newCall(authed(Request.Builder().url(url)).patch(body.toString().toRequestBody(json)).build()).execute().use { r ->
            if (r.code == 422) return false
            val text = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw IOException("PATCH ${redact(url)} -> ${r.code}: ${text.take(180)}")
            return true
        }
    }

    /** Quita el prefijo del API para no exponer detalles innecesarios en errores. */
    private fun redact(url: String) = url.removePrefix("https://api.github.com/repos/")
}
