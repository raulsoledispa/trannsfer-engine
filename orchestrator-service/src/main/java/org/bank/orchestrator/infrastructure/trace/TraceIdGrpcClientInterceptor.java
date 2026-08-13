package org.bank.orchestrator.infrastructure.trace;

import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.Channel;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.ContextNotActiveException;
import jakarta.inject.Inject;

@ApplicationScoped
public class TraceIdGrpcClientInterceptor implements ClientInterceptor {

    private static final Metadata.Key<String> TRACE_ID =
            Metadata.Key.of(TraceIdFilter.HEADER.toLowerCase(), Metadata.ASCII_STRING_MARSHALLER);

    @Inject
    TraceContext traceContext;

    @Override
    public <RequestT, ResponseT> ClientCall<RequestT, ResponseT> interceptCall(
            MethodDescriptor<RequestT, ResponseT> method, io.grpc.CallOptions callOptions, Channel next) {
        ClientCall<RequestT, ResponseT> call = next.newCall(method, callOptions);
        return new ForwardingClientCall.SimpleForwardingClientCall<>(call) {
            @Override
            public void start(Listener<ResponseT> responseListener, Metadata headers) {
                try {
                    String traceId = traceContext.traceId();
                    if (traceId != null) {
                        headers.put(TRACE_ID, traceId);
                    }
                } catch (ContextNotActiveException ignored) {
                }
                super.start(responseListener, headers);
            }
        };
    }
}
