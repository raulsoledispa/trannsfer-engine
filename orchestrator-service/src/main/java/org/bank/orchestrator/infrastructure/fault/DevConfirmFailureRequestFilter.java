package org.bank.orchestrator.infrastructure.fault;

import io.quarkus.arc.profile.IfBuildProfile;
import jakarta.ws.rs.ConstrainedTo;
import jakarta.ws.rs.RuntimeType;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.ext.Provider;

@Provider
@ConstrainedTo(RuntimeType.SERVER)
@IfBuildProfile("dev")
public class DevConfirmFailureRequestFilter implements ContainerRequestFilter {

    static final String HEADER = "X-Dev-Fail-Confirm";

    private final DevConfirmFailureContext failureContext;

    public DevConfirmFailureRequestFilter(DevConfirmFailureContext failureContext) {
        this.failureContext = failureContext;
    }

    @Override
    public void filter(ContainerRequestContext requestContext) {
        if ("unavailable".equalsIgnoreCase(requestContext.getHeaderString(HEADER))) {
            failureContext.requestConfirmFailure();
        }
    }
}
