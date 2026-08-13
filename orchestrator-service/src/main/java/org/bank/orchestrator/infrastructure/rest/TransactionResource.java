package org.bank.orchestrator.infrastructure.rest;

import io.smallrye.common.annotation.RunOnVirtualThread;
import io.smallrye.mutiny.Multi;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.bank.orchestrator.application.CreateTransferResult;
import org.bank.orchestrator.application.CreateTransferUseCase;
import org.bank.orchestrator.application.GetTransferResult;
import org.bank.orchestrator.application.GetTransferUseCase;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.infrastructure.event.SseTransferEventPublisher;
import org.bank.orchestrator.infrastructure.trace.TraceContext;
import org.jboss.resteasy.reactive.RestStreamElementType;

@Path("/api/v1/transactions")
@Produces(MediaType.APPLICATION_JSON)
public class TransactionResource {

    private final CreateTransferUseCase createTransferUseCase;
    private final GetTransferUseCase getTransferUseCase;
    private final SseTransferEventPublisher eventPublisher;
    private final TraceContext traceContext;

    public TransactionResource(
            CreateTransferUseCase createTransferUseCase,
            GetTransferUseCase getTransferUseCase,
            SseTransferEventPublisher eventPublisher,
            TraceContext traceContext) {
        this.createTransferUseCase = createTransferUseCase;
        this.getTransferUseCase = getTransferUseCase;
        this.eventPublisher = eventPublisher;
        this.traceContext = traceContext;
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @RunOnVirtualThread
    public Response createTransaction(
            CreateTransactionRequest request, @HeaderParam("Idempotency-Key") String idempotencyKey) {
        CreateTransferResult result = createTransferUseCase.createTransfer(
                TransactionRestMapper.toCommand(request, idempotencyKey, traceContext.traceId()));
        if (result instanceof CreateTransferResult.LedgerUnavailable unavailable) {
            return Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .entity(new ApiError(
                            "LEDGER_UNAVAILABLE",
                            "No pudimos procesar la transferencia en este momento. No se confirmó ningún movimiento.",
                            unavailable.transfer().transactionId().value(),
                            traceContext.traceId()))
                    .build();
        }
        return Response.status(statusFor(result)).entity(TransactionRestMapper.toResponse(transferFrom(result))).build();
    }

    @GET
    @Path("/{transactionId}")
    @RunOnVirtualThread
    public Response getTransaction(@PathParam("transactionId") String transactionId) {
        GetTransferResult result = getTransferUseCase.getTransfer(new TransactionId(transactionId));
        return switch (result) {
            case GetTransferResult.Found found -> Response.ok(TransactionRestMapper.toResponse(found.transfer())).build();
            case GetTransferResult.NotFound ignored -> Response.status(Response.Status.NOT_FOUND).build();
        };
    }

    @GET
    @Path("/stream")
    @Produces(MediaType.SERVER_SENT_EVENTS)
    @RestStreamElementType(MediaType.APPLICATION_JSON)
    public Multi<TransactionResponse> streamTransactions() {
        return eventPublisher.stream().map(TransactionRestMapper::toResponse);
    }

    private static org.bank.orchestrator.domain.Transfer transferFrom(CreateTransferResult result) {
        return switch (result) {
            case CreateTransferResult.Existing existing -> existing.transfer();
            case CreateTransferResult.LedgerUnavailable unavailable -> unavailable.transfer();
            case CreateTransferResult.Completed completed -> completed.transfer();
            case CreateTransferResult.Rejected rejected -> rejected.transfer();
            case CreateTransferResult.CancelledCompensated cancelled -> cancelled.transfer();
            case CreateTransferResult.CompensationFailed failed -> failed.transfer();
        };
    }

    private static Response.Status statusFor(CreateTransferResult result) {
        return result instanceof CreateTransferResult.Existing ? Response.Status.OK : Response.Status.CREATED;
    }
}
