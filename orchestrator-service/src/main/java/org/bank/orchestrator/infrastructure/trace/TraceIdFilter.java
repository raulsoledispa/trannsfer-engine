package org.bank.orchestrator.infrastructure.trace;

import jakarta.annotation.Priority;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.ext.Provider;
import java.util.UUID;

@Provider
@Priority(Priorities.HEADER_DECORATOR)
public class TraceIdFilter implements ContainerRequestFilter, ContainerResponseFilter {

    static final String HEADER = "X-Trace-Id";

    @Inject
    TraceContext traceContext;

    @Override
    public void filter(ContainerRequestContext requestContext) {
        String suppliedTraceId = requestContext.getHeaderString(HEADER);
        traceContext.setTraceId(suppliedTraceId == null || suppliedTraceId.isBlank()
                ? UUID.randomUUID().toString()
                : suppliedTraceId);
    }

    @Override
    public void filter(ContainerRequestContext requestContext, ContainerResponseContext responseContext) {
        responseContext.getHeaders().putSingle(HEADER, traceContext.traceId());
    }
}
