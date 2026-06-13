package com.passport.bot;

import java.util.Set;

/**
 * Allowlist de seguridad (§8.1): el bot responde SOLO a los {@code chat_id}
 * autorizados. Un bot abierto = cualquiera escribe en tu PASS.
 */
public final class Authorization {

    private final Set<Long> allowed;

    public Authorization(Set<Long> allowed) {
        this.allowed = Set.copyOf(allowed);
    }

    public boolean isAllowed(long chatId) {
        return allowed.contains(chatId);
    }
}
