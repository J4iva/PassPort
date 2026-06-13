package com.passport.bot;

import com.passport.core.repo.GitException;
import com.passport.core.repo.GitGateway;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.transport.CredentialsProvider;
import org.eclipse.jgit.transport.PushResult;
import org.eclipse.jgit.transport.RemoteRefUpdate;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Implementación de {@link GitGateway} con JGit contra el repo de sync por HTTPS.
 *
 * <p>Autenticación con PAT de GitHub (§8.5/§8.6): el token se pasa como credencial y
 * NUNCA se escribe en disco ni en logs. Sigue el flujo de §7: {@code update()} antes
 * de escribir, {@code commitAllAndPush()} al final con reintento si el push es rechazado.
 */
public final class JGitGateway implements GitGateway {

    private final String repoUrl;
    private final Path workDir;
    private final CredentialsProvider credentials;
    private final PersonIdent author;
    private Git git;

    /**
     * @param cfg         configuración (repo, identidad de commits).
     * @param accessToken token de acceso de GitHub (de Device Flow o PAT). GitHub lo
     *                    acepta como usuario con contraseña vacía en HTTPS básico.
     */
    public JGitGateway(Config cfg, String accessToken) {
        this.repoUrl = cfg.syncRepoUrl;
        this.workDir = cfg.workDir.toAbsolutePath();
        this.credentials = new UsernamePasswordCredentialsProvider(accessToken, "");
        this.author = new PersonIdent(cfg.gitUserName, cfg.gitUserEmail);
    }

    @Override
    public Path workTree() {
        return workDir;
    }

    @Override
    public void update() throws GitException {
        try {
            if (Files.isDirectory(workDir.resolve(".git"))) {
                git = Git.open(workDir.toFile());
                git.pull().setCredentialsProvider(credentials).call();
            } else {
                git = Git.cloneRepository()
                        .setURI(repoUrl)
                        .setDirectory(workDir.toFile())
                        .setCredentialsProvider(credentials)
                        .call();
            }
        } catch (Exception e) {
            throw new GitException("No se pudo clonar/actualizar el repo de sync", e);
        }
    }

    @Override
    public void commitAllAndPush(String message) throws GitException {
        if (git == null) {
            throw new GitException("update() debe llamarse antes de commitAllAndPush()");
        }
        try {
            git.add().addFilepattern(".").call();
            git.commit().setMessage(message).setAuthor(author).setCommitter(author).call();
            if (!push()) {
                // Otro dispositivo empujó: traer y reintentar una vez (LWW resuelve el resto).
                git.pull().setCredentialsProvider(credentials).call();
                if (!push()) {
                    throw new GitException("Push rechazado tras reintentar");
                }
            }
        } catch (GitException e) {
            throw e;
        } catch (Exception e) {
            throw new GitException("Fallo en commit/push", e);
        }
    }

    private boolean push() throws GitException {
        try {
            Iterable<PushResult> results = git.push().setCredentialsProvider(credentials).call();
            for (PushResult result : results) {
                for (RemoteRefUpdate update : result.getRemoteUpdates()) {
                    RemoteRefUpdate.Status st = update.getStatus();
                    if (st != RemoteRefUpdate.Status.OK && st != RemoteRefUpdate.Status.UP_TO_DATE) {
                        return false;
                    }
                }
            }
            return true;
        } catch (Exception e) {
            throw new GitException("Fallo al hacer push", e);
        }
    }
}
