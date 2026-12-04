package com.devforge.common.security;

import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Component;

/**
 * Revokes a user's server-side sessions (Spring Session indexes them by principal name), e.g.
 * signing out other devices after a password change or every device after account deletion.
 */
@Component
public class SessionRevoker {

    private final FindByIndexNameSessionRepository<? extends Session> sessions;

    public SessionRevoker(FindByIndexNameSessionRepository<? extends Session> sessions) {
        this.sessions = sessions;
    }

    /** Deletes every session of the principal except {@code keepSessionId} (may be null). */
    public void revokeOthers(String principalName, String keepSessionId) {
        sessions.findByPrincipalName(principalName).keySet().stream()
                .filter(id -> !id.equals(keepSessionId))
                .forEach(sessions::deleteById);
    }

    public void revokeAll(String principalName) {
        revokeOthers(principalName, null);
    }
}
