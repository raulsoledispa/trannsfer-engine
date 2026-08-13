package org.bank.orchestrator.infrastructure.fault;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptor;
import io.grpc.ForwardingClientCall;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.quarkus.grpc.GlobalInterceptor;
import jakarta.enterprise.context.ApplicationScoped;

// Deliberately not @IfBuildProfile: interceptor registrations are resolved from the build-time
// class index, which still lists a class whose bean the profile removed, so the pairing breaks
// channel creation in production. The interceptor therefore ships everywhere and stays inert
// instead — only DevConfirmFailureRequestFilter, which is dev-only, can ever set the flag it
// reads, so no header can inject a fault into a production build.
@ApplicationScoped
@GlobalInterceptor
public class DevConfirmFailureGrpcClientInterceptor implements ClientInterceptor {

    static final String CONFIRM_TRANSACTION = "bank.ledger.v1.LedgerService/ConfirmTransaction";
    static final Metadata.Key<String> FAILURE =
            Metadata.Key.of("x-dev-fail-confirm", Metadata.ASCII_STRING_MARSHALLER);

    private final DevConfirmFailureContext failureContext;

    public DevConfirmFailureGrpcClientInterceptor(DevConfirmFailureContext failureContext) {
        this.failureContext = failureContext;
    }

    @Override
    public <RequestT, ResponseT> ClientCall<RequestT, ResponseT> interceptCall(
            MethodDescriptor<RequestT, ResponseT> method, CallOptions callOptions, Channel next) {
        ClientCall<RequestT, ResponseT> call = next.newCall(method, callOptions);
        return new ForwardingClientCall.SimpleForwardingClientCall<>(call) {
            @Override
            public void start(Listener<ResponseT> responseListener, Metadata headers) {
                if (CONFIRM_TRANSACTION.equals(method.getFullMethodName()) && failureContext.confirmFailureRequested()) {
                    headers.put(FAILURE, "unavailable");
                }
                super.start(responseListener, headers);
            }
        };
    }
}
