package com.passport.app.git

import com.passport.core.repo.GitException
import com.passport.core.repo.GitGateway
import com.passport.core.util.Validation
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/**
 * Implementación de [GitGateway] para Android usando la **GitHub Git Data API** (no JGit, que no
 * corre en Android). Mantiene un workTree en disco (bajo `filesDir`) para que `RepoWriter`,
 * `SubjectResolver` y `Manifest` del núcleo funcionen **sin cambios**:
 *
 *  - [update]: limpia el workTree, lee el HEAD remoto y materializa su árbol en disco.
 *  - [commitAllAndPush]: difunde los ficheros del workTree contra el árbol remoto, sube blobs solo
 *    de los nuevos/cambiados y crea un commit ATÓMICO (blob→tree→commit→ref). Reintenta si la rama
 *    avanzó (no fast-forward), igual que el `pull+retry` de `JGitGateway`.
 *
 * Nota: por simplicidad materializa todos los blobs del árbol (suficiente para un repo de tamaño
 * normal/de pruebas); para repos muy grandes convendría materializar solo lo que el núcleo lee.
 */
class AndroidRestGateway(
    token: String,
    owner: String,
    repo: String,
    private val branch: String,
    private val worktree: Path,
    private val authorName: String = "PassPort",
    private val authorEmail: String = "passport@local",
) : GitGateway {

    private val api = GitHubRestClient(token, owner, repo)
    private var remoteCommitSha: String? = null
    private var remoteTreeSha: String? = null
    private var remoteBlobs: Map<String, GitHubRestClient.TreeEntry> = emptyMap() // path posix -> entrada (sha + size)

    override fun workTree(): Path = worktree

    override fun update() {
        try {
            cleanWorktree()
            Files.createDirectories(worktree)
            syncRemoteMeta()
            // Materializar el contenido remoto para que el núcleo resuelva asignaturas, manifest y
            // colisiones de notas igual que en el escritorio.
            //
            // CONTINGENCIA: los `path` provienen ÍNTEGRAMENTE de la GitHub API (entrada NO confiable;
            // la Git Data API admite trees con `..` o rutas absolutas). Antes de escribir cada blob:
            //  1) se NORMALIZA y se confina al worktree (anti path-traversal: un `../shared_prefs/...`
            //     podría sobrescribir el token cifrado o la BD dentro del sandbox de la app);
            //  2) se acota el tamaño por blob (PASS ignora > 256 KiB, así que ninguno legítimo lo
            //     supera) y el total del árbol (anti-DoS por disco lleno).
            val root = worktree.normalize()
            var totalBytes = 0L // sobre bytes REALES descargados, no sobre el `size` declarado por la API
            remoteBlobs.forEach { (path, entry) ->
                val dest = worktree.resolve(path).normalize()
                if (!dest.startsWith(root)) {
                    throw GitException("Ruta remota fuera del worktree (posible path traversal): $path")
                }
                // Tope por blob con el `size` DECLARADO: rechaza un blob enorme sin llegar a descargarlo.
                if (entry.size > MAX_BLOB_BYTES) {
                    throw GitException("Blob remoto demasiado grande: $path (${entry.size} bytes)")
                }
                val content = api.blobContent(entry.sha)
                // Defensa en profundidad: el `size` declarado podría mentir (API no confiable). Tanto el
                // tope por blob como el AGREGADO se aplican sobre los bytes REALES descargados, así una
                // API que declare `size:0` no puede burlar el límite anti-DoS por disco.
                if (content.size > MAX_BLOB_BYTES) {
                    throw GitException("Blob remoto demasiado grande tras descargar: $path (${content.size} bytes)")
                }
                totalBytes += content.size
                if (totalBytes > MAX_TREE_BYTES) {
                    throw GitException("El árbol remoto supera el tope de materialización ($MAX_TREE_BYTES bytes)")
                }
                dest.parent?.let { Files.createDirectories(it) }
                Files.write(dest, content)
            }
        } catch (e: GitException) {
            throw e
        } catch (e: Exception) {
            throw GitException("No se pudo sincronizar con el remoto: " + e.message, e)
        }
    }

    override fun commitAllAndPush(message: String) {
        try {
            var attempt = 0
            while (true) {
                attempt++
                val changed = buildChangedEntries()
                if (changed.isEmpty()) return // nada que subir

                val treeSha = api.createTree(remoteTreeSha, changed)
                val parents = remoteCommitSha?.let { listOf(it) } ?: emptyList()
                val commitSha = api.createCommit(message, treeSha, parents, authorName, authorEmail)

                val pushed = if (remoteCommitSha == null) {
                    api.createRef(branch, commitSha); true
                } else {
                    api.updateRef(branch, commitSha)
                }
                if (pushed) {
                    remoteCommitSha = commitSha
                    remoteTreeSha = treeSha
                    return
                }
                // No fast-forward: otro cliente empujó. Refrescar metadatos del remoto (sin tocar el
                // workTree, que tiene los ficheros recién escritos) y reintentar.
                if (attempt >= 3) throw GitException("push rechazado tras varios reintentos (no fast-forward)")
                syncRemoteMeta()
            }
        } catch (e: GitException) {
            throw e
        } catch (e: Exception) {
            throw GitException("No se pudo subir al remoto: " + e.message, e)
        }
    }

    /** Lee HEAD remoto + árbol (solo metadatos: shas), sin tocar el workTree. */
    private fun syncRemoteMeta() {
        val head = api.branchHead(branch)
        if (head == null) {
            remoteCommitSha = null
            remoteTreeSha = null
            remoteBlobs = emptyMap()
            return
        }
        val (commitSha, treeSha) = head
        remoteCommitSha = commitSha
        remoteTreeSha = treeSha
        remoteBlobs = api.treeBlobs(treeSha).associateBy { it.path }
    }

    /** Sube blobs de los ficheros del workTree que difieren del remoto y devuelve sus entradas. */
    private fun buildChangedEntries(): List<GitHubRestClient.TreeEntry> {
        val changed = ArrayList<GitHubRestClient.TreeEntry>()
        Files.walk(worktree).use { stream ->
            stream.filter { Files.isRegularFile(it) }.forEach { file ->
                val rel = worktree.relativize(file).toString().replace('\\', '/')
                val content = Files.readAllBytes(file)
                if (remoteBlobs[rel]?.sha != gitBlobSha(content)) {
                    val blobSha = api.createBlob(content)
                    changed.add(GitHubRestClient.TreeEntry(rel, "100644", "blob", blobSha))
                }
            }
        }
        return changed
    }

    private fun cleanWorktree() {
        if (!Files.exists(worktree)) return
        Files.walk(worktree).use { stream ->
            stream.sorted(Comparator.reverseOrder())
                .filter { it != worktree }
                .forEach { Files.deleteIfExists(it) }
        }
    }

    /** SHA-1 del objeto blob de git: sha1("blob <len>" + NUL + contenido). Para diffear con el remoto. */
    private fun gitBlobSha(content: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-1")
        md.update(("blob " + content.size).toByteArray(Charsets.UTF_8))
        md.update(0.toByte()) // separador NUL del header de git
        md.update(content)
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        /** Tope por blob: PASS ya ignora ficheros > 256 KiB, así que ningún blob legítimo lo supera. */
        private val MAX_BLOB_BYTES: Long = Validation.MAX_FILE_BYTES.toLong()
        /** Tope agregado del árbol materializado (anti-DoS por disco). Generoso para un repo personal. */
        private const val MAX_TREE_BYTES: Long = 64L * 1024 * 1024
    }
}
