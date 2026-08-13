package org.bank.orchestrator.infrastructure.trace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.core.MultivaluedHashMap;
import java.io.InputStream;
import org.junit.jupiter.api.Test;

class TracePropagationTest {

    @Test
    void givenAnIngressTraceId_whenFilteringTheResponse_thenTheSameTraceIdIsReturned() {
        TraceContext traceContext = new TraceContext();
        TraceIdFilter filter = new TraceIdFilter();
        filter.traceContext = traceContext;
        ContainerRequestContext request = mock(ContainerRequestContext.class);
        ContainerResponseContext response = mock(ContainerResponseContext.class);
        MultivaluedHashMap<String, Object> headers = new MultivaluedHashMap<>();
        when(request.getHeaderString(TraceIdFilter.HEADER)).thenReturn("trace-123");
        when(response.getHeaders()).thenReturn(headers);

        filter.filter(request);
        filter.filter(request, response);

        assertThat(headers.getFirst(TraceIdFilter.HEADER)).isEqualTo("trace-123");
    }

    @Test
    void givenAnIngressTraceId_whenCallingTheLedger_thenItIsSentAsGrpcMetadata() {
        TraceContext traceContext = new TraceContext();
        traceContext.setTraceId("trace-456");
        TraceIdGrpcClientInterceptor interceptor = new TraceIdGrpcClientInterceptor();
        interceptor.traceContext = traceContext;
        CapturingClientCall call = new CapturingClientCall();
        Channel channel = new Channel() {
            @Override
            public String authority() {
                return "ledger-service";
            }

            @Override
            public <RequestT, ResponseT> ClientCall<RequestT, ResponseT> newCall(
                    MethodDescriptor<RequestT, ResponseT> method, CallOptions callOptions) {
                @SuppressWarnings("unchecked")
                ClientCall<RequestT, ResponseT> typedCall = (ClientCall<RequestT, ResponseT>) call;
                return typedCall;
            }
        };

        ClientCall<String, String> intercepted = interceptor.interceptCall(method(), CallOptions.DEFAULT, channel);
        intercepted.start(new ClientCall.Listener<>() {}, new Metadata());

        assertThat(call.headers.get(Metadata.Key.of("x-trace-id", Metadata.ASCII_STRING_MARSHALLER)))
                .isEqualTo("trace-456");
    }

    private static MethodDescriptor<String, String> method() {
        MethodDescriptor.Marshaller<String> marshaller = new MethodDescriptor.Marshaller<>() {
            @Override
            public InputStream stream(String value) {
                return InputStream.nullInputStream();
            }

            @Override
            public String parse(InputStream stream) {
                return "";
            }
        };
        return MethodDescriptor.<String, String>newBuilder()
                .setType(MethodDescriptor.MethodType.UNARY)
                .setFullMethodName("bank.ledger.v1.LedgerService/ReserveFunds")
                .setRequestMarshaller(marshaller)
                .setResponseMarshaller(marshaller)
                .build();
    }

    private static final class CapturingClientCall extends ClientCall<String, String> {

        private Metadata headers;

        @Override
        public void start(Listener<String> responseListener, Metadata headers) {
            this.headers = headers;
        }

        @Override
        public void request(int numMessages) {
        }

        @Override
        public void cancel(String message, Throwable cause) {
        }

        @Override
        public void halfClose() {
        }

        @Override
        public void sendMessage(String message) {
        }
    }
}
