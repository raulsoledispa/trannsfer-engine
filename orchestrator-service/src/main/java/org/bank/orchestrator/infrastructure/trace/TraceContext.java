package org.bank.orchestrator.infrastructure.trace;

import jakarta.enterprise.context.RequestScoped;

@RequestScoped
public class TraceContext {

    private String traceId;

    public String traceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }
}
