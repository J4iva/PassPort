package com.passport.core.service;

import com.passport.core.repo.GitGateway;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** GitGateway de prueba: usa una carpeta temporal y registra los commits, sin red. */
final class FakeGitGateway implements GitGateway {

    private final Path workTree;
    final List<String> commits = new ArrayList<>();
    int updates = 0;

    FakeGitGateway(Path workTree) {
        this.workTree = workTree;
    }

    @Override
    public Path workTree() {
        return workTree;
    }

    @Override
    public void update() {
        updates++;
    }

    @Override
    public void commitAllAndPush(String message) {
        commits.add(message);
    }
}
