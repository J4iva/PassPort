package com.passport.app.git

import com.passport.core.repo.GitException
import com.passport.core.repo.GitGateway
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
    private var remoteBlobs: Map<String, String> = emptyMap() // path posix -> blobSha

    override fun workTree(): Path = worktree

    override fun update() {
        try {
            cleanWorktree()
            Files.createDirectories(worktree)
            syncRemoteMeta()
            // Materializar el contenido remoto para que el núcleo resuelva asignaturas, manifest y
            // colisiones de notas igual que en el escritorio.
            remoteBlobs.forEach { (path, sha) ->
                val dest = worktree.resolve(path)
                Files.createDirectories(dest.parent)
                Files.write(dest, api.blobContent(sha))
            }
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
        remoteBlobs = api.treeBlobs(treeSha).associate { it.path to it.sha }
    }

    /** Sube blobs de los ficheros del workTree que difieren del remoto y devuelve sus entradas. */
    private fun buildChangedEntries(): List<GitHubRestClient.TreeEntry> {
        val changed = ArrayList<GitHubRestClient.TreeEntry>()
        Files.walk(worktree).use { stream ->
            stream.filter { Files.isRegularFile(it) }.forEach { file ->
                val rel = worktree.relativize(file).toString().replace('\\', '/')
                val content = Files.readAllBytes(file)
                if (remoteBlobs[rel] != gitBlobSha(content)) {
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
}
