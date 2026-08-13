package org.bank.orchestrator.infrastructure.rest;

import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import org.bank.orchestrator.application.LedgerTransportFailure;

@Provider
public class LedgerTransportFailureMapper implements ExceptionMapper<LedgerTransportFailure> {

    @Override
    public Response toResponse(LedgerTransportFailure exception) {
        return Response.status(Response.Status.SERVICE_UNAVAILABLE)
                .entity(new ApiError("The transaction cannot be processed at this time."))
                .build();
    }
}
