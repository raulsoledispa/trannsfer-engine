package org.bank.ledger.infrastructure.fault;

import io.grpc.Metadata;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.Status;
import io.quarkus.grpc.GlobalInterceptor;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;

@ApplicationScoped
@GlobalInterceptor
public class DevConfirmFailureGrpcServerInterceptor implements ServerInterceptor {

    private static final String CONFIRM_TRANSACTION = "bank.ledger.v1.LedgerService/ConfirmTransaction";
    private static final Metadata.Key<String> FAILURE =
            Metadata.Key.of("x-dev-fail-confirm", Metadata.ASCII_STRING_MARSHALLER);

    private final boolean enabled;

    public DevConfirmFailureGrpcServerInterceptor(
            @ConfigProperty(name = "ledger.dev-confirm-failure.enabled", defaultValue = "false") boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public <RequestT, ResponseT> ServerCall.Listener<RequestT> interceptCall(
            ServerCall<RequestT, ResponseT> call,
            Metadata headers,
            ServerCallHandler<RequestT, ResponseT> next) {
        if (enabled
                && CONFIRM_TRANSACTION.equals(call.getMethodDescriptor().getFullMethodName())
                && "unavailable".equals(headers.get(FAILURE))) {
            call.close(Status.UNAVAILABLE.withDescription("development confirm failure"), new Metadata());
            return new ServerCall.Listener<>() {};
        }
        return next.startCall(call, headers);
    }
}
