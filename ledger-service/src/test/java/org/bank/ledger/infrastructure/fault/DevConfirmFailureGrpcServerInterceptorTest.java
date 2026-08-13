package org.bank.ledger.infrastructure.fault;

import static org.assertj.core.api.Assertions.assertThat;

import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.Status;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bank.contracts.ledger.v1.ConfirmTransactionRequest;
import org.bank.contracts.ledger.v1.ConfirmTransactionResponse;
import org.bank.contracts.ledger.v1.LedgerServiceGrpc;
import org.junit.jupiter.api.Test;

class DevConfirmFailureGrpcServerInterceptorTest {

    private static final Metadata.Key<String> FAILURE =
            Metadata.Key.of("x-dev-fail-confirm", Metadata.ASCII_STRING_MARSHALLER);

    private final DevConfirmFailureGrpcServerInterceptor interceptor = new DevConfirmFailureGrpcServerInterceptor(true);

    @Test
    void givenTheDevFailureHeader_whenConfirmingTransaction_thenUnavailableIsReturnedBeforeTheHandlerRuns() {
        var call = new CapturingServerCall<>(LedgerServiceGrpc.getConfirmTransactionMethod());
        var headers = new Metadata();
        headers.put(FAILURE, "unavailable");
        var handlerInvoked = new AtomicBoolean();

        interceptor.interceptCall(call, headers, handler(handlerInvoked));

        assertThat(handlerInvoked).isFalse();
        assertThat(call.closedStatus.getCode()).isEqualTo(Status.Code.UNAVAILABLE);
    }

    @Test
    void givenNoDevFailureHeader_whenConfirmingTransaction_thenTheHandlerRunsNormally() {
        var call = new CapturingServerCall<>(LedgerServiceGrpc.getConfirmTransactionMethod());
        var handlerInvoked = new AtomicBoolean();

        interceptor.interceptCall(call, new Metadata(), handler(handlerInvoked));

        assertThat(handlerInvoked).isTrue();
        assertThat(call.closedStatus).isNull();
    }

    @Test
    void givenTheDevFailureIsDisabled_whenConfirmingTransaction_thenTheHandlerRunsNormally() {
        var disabledInterceptor = new DevConfirmFailureGrpcServerInterceptor(false);
        var call = new CapturingServerCall<>(LedgerServiceGrpc.getConfirmTransactionMethod());
        var headers = new Metadata();
        headers.put(FAILURE, "unavailable");
        var handlerInvoked = new AtomicBoolean();

        disabledInterceptor.interceptCall(call, headers, handler(handlerInvoked));

        assertThat(handlerInvoked).isTrue();
        assertThat(call.closedStatus).isNull();
    }

    private static ServerCallHandler<ConfirmTransactionRequest, ConfirmTransactionResponse> handler(
            AtomicBoolean handlerInvoked) {
        return (call, headers) -> {
            handlerInvoked.set(true);
            return new ServerCall.Listener<>() {};
        };
    }

    private static final class CapturingServerCall<RequestT, ResponseT> extends ServerCall<RequestT, ResponseT> {

        private final MethodDescriptor<RequestT, ResponseT> methodDescriptor;
        private Status closedStatus;

        private CapturingServerCall(MethodDescriptor<RequestT, ResponseT> methodDescriptor) {
            this.methodDescriptor = methodDescriptor;
        }

        @Override
        public void request(int count) {}

        @Override
        public void sendHeaders(Metadata headers) {}

        @Override
        public void sendMessage(ResponseT message) {}

        @Override
        public void close(Status status, Metadata trailers) {
            this.closedStatus = status;
        }

        @Override
        public boolean isCancelled() {
            return false;
        }

        @Override
        public MethodDescriptor<RequestT, ResponseT> getMethodDescriptor() {
            return methodDescriptor;
        }
    }
}
