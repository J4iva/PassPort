package com.passport.app

import com.passport.core.repo.GitGateway
import java.nio.file.Files
import java.nio.file.Path

/**
 * GitGateway de prueba para el incremento 6.0: escribe en un workTree local real (bajo el
 * cacheDir de la app) y NO sincroniza con ningún remoto. Su única misión es **demostrar que
 * `passport-core` corre on-device**: al aplicar un Intent, los writers del core escriben de
 * verdad ficheros con `java.nio.file` (vía desugaring nio) en este directorio.
 *
 * En 6.1 se sustituye por `AndroidJGitGateway` (JGit: clone/pull/commit/push reales).
 */
class InMemoryGitGateway(private val worktree: Path) : GitGateway {

    init {
        Files.createDirectories(worktree)
    }

    override fun workTree(): Path = worktree

    override fun update() {
        // no-op: en 6.0 no hay remoto que sincronizar.
    }

    override fun commitAllAndPush(message: String) {
        // no-op: en 6.0 solo demostramos la escritura local del core.
    }
}
