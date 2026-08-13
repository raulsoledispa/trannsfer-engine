package org.bank.orchestrator.infrastructure.fault;

import jakarta.enterprise.context.RequestScoped;

// Injected by DevConfirmFailureGrpcClientInterceptor, which must remain a bean in every build,
// so this cannot be profile-scoped either. It stays false unless the dev-only
// DevConfirmFailureRequestFilter sets it.
@RequestScoped
public class DevConfirmFailureContext {

    private boolean confirmFailureRequested;

    public boolean confirmFailureRequested() {
        return confirmFailureRequested;
    }

    public void requestConfirmFailure() {
        confirmFailureRequested = true;
    }
}
