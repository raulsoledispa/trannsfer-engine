package org.bank.orchestrator.infrastructure.fault;

import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.enterprise.context.RequestScoped;

@RequestScoped
@IfBuildProfile("dev")
public class DevConfirmFailureContext {

    private boolean confirmFailureRequested;

    public boolean confirmFailureRequested() {
        return confirmFailureRequested;
    }

    public void requestConfirmFailure() {
        confirmFailureRequested = true;
    }
}
