package org.bank.orchestrator.application;

import jakarta.enterprise.context.ApplicationScoped;
import org.bank.orchestrator.domain.ConfirmOutcome;
import org.bank.orchestrator.domain.CompensateOutcome;
import org.bank.orchestrator.domain.AuditOutcome;
import org.bank.orchestrator.domain.LedgerPort;
import org.bank.orchestrator.domain.ReserveOutcome;
import org.bank.orchestrator.domain.SagaStep;
import org.bank.orchestrator.domain.TraceId;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.TransactionEventPublisher;
import org.bank.orchestrator.domain.Transfer;
import org.bank.orchestrator.domain.TransferCreation;
import org.bank.orchestrator.domain.TransferRepository;

@ApplicationScoped
public class CreateTransferUseCase {

    private final LedgerPort ledgerPort;
    private final TransferRepository transferRepository;
    private final TransactionEventPublisher transactionEventPublisher;
    private final TransferAuditEventFactory auditEventFactory;

    public CreateTransferUseCase(
            LedgerPort ledgerPort,
            TransferRepository transferRepository,
            TransactionEventPublisher transactionEventPublisher,
            TransferAuditEventFactory auditEventFactory) {
        this.ledgerPort = ledgerPort;
        this.transferRepository = transferRepository;
        this.transactionEventPublisher = transactionEventPublisher;
        this.auditEventFactory = auditEventFactory;
    }

    public CreateTransferResult createTransfer(CreateTransferCommand command) {
        Transfer pending = Transfer.open(
                command.transactionId(),
                command.sourceAccountId(),
                command.targetAccountId(),
                command.amount());
        return switch (transferRepository.createIfAbsent(pending, auditEventFactory.opened(pending, command.traceId()))) {
            case TransferCreation.Created ignored -> createNewTransfer(pending, command.traceId());
            case TransferCreation.AlreadyExists alreadyExists -> existingTransfer(command, alreadyExists.transfer());
        };
    }

    private CreateTransferResult createNewTransfer(Transfer pending, TraceId traceId) {
        transactionEventPublisher.publish(pending);

        try {
            ReserveOutcome reserveOutcome = ledgerPort.reserveFunds(
                    pending.transactionId(), pending.sourceAccountId(), pending.targetAccountId(), pending.amount());
            return switch (reserveOutcome) {
                case ReserveOutcome.Reserved ignored -> confirm(pending, pending.fundsReserved(), traceId);
                case ReserveOutcome.InsufficientFunds ignored -> reject(pending, traceId);
                case ReserveOutcome.AccountNotFound ignored -> reject(pending, traceId);
            };
        } catch (LedgerTransportFailure ignored) {
            Transfer unavailable = pending.ledgerUnavailable();
            saveAndPublishTransportFailure(pending, unavailable, SagaStep.RESERVE, traceId);
            return new CreateTransferResult.LedgerUnavailable(unavailable);
        }
    }

    private CreateTransferResult confirm(Transfer pending, Transfer reserved, TraceId traceId) {
        saveAndPublish(pending, reserved, SagaStep.RESERVE, AuditOutcome.SUCCEEDED, traceId);
        try {
            ConfirmOutcome confirmOutcome = ledgerPort.confirmTransaction(reserved.transactionId());
            return switch (confirmOutcome) {
                case ConfirmOutcome.Confirmed ignored -> complete(reserved, traceId);
                case ConfirmOutcome.NotReserved ignored -> compensateAfterConfirmationRejection(reserved, traceId);
                case ConfirmOutcome.AccountNotFound ignored -> compensateAfterConfirmationRejection(reserved, traceId);
            };
        } catch (LedgerTransportFailure ignored) {
            saveAndPublishTransportFailure(reserved, reserved, SagaStep.CONFIRM, traceId);
            return compensate(reserved, traceId);
        }
    }

    private CreateTransferResult reject(Transfer pending, TraceId traceId) {
        Transfer rejected = pending.reservationRejected();
        saveAndPublish(pending, rejected, SagaStep.RESERVE, AuditOutcome.BUSINESS_REJECTED, traceId);
        return new CreateTransferResult.Rejected(rejected);
    }

    private CreateTransferResult complete(Transfer reserved, TraceId traceId) {
        Transfer completed = reserved.confirmed();
        saveAndPublish(reserved, completed, SagaStep.CONFIRM, AuditOutcome.SUCCEEDED, traceId);
        return new CreateTransferResult.Completed(completed);
    }

    private CreateTransferResult compensateAfterConfirmationRejection(Transfer reserved, TraceId traceId) {
        saveAndPublish(reserved, reserved, SagaStep.CONFIRM, AuditOutcome.BUSINESS_REJECTED, traceId);
        return compensate(reserved, traceId);
    }

    private CreateTransferResult compensate(Transfer reserved, TraceId traceId) {
        try {
            CompensateOutcome compensateOutcome = ledgerPort.compensateTransaction(reserved.transactionId());
            return switch (compensateOutcome) {
                case CompensateOutcome.Compensated ignored -> cancelled(reserved, traceId);
                case CompensateOutcome.NothingToCompensate ignored -> cancelled(reserved, traceId);
            };
        } catch (LedgerTransportFailure ignored) {
            Transfer failed = reserved.compensationFailed();
            saveAndPublishTransportFailure(reserved, failed, SagaStep.COMPENSATE, traceId);
            return new CreateTransferResult.CompensationFailed(failed);
        }
    }

    private CreateTransferResult cancelled(Transfer reserved, TraceId traceId) {
        Transfer compensated = reserved.compensated();
        saveAndPublish(reserved, compensated, SagaStep.COMPENSATE, AuditOutcome.SUCCEEDED, traceId);
        return new CreateTransferResult.CancelledCompensated(compensated);
    }

    private void saveAndPublish(
            Transfer previous, Transfer next, SagaStep step, AuditOutcome outcome, TraceId traceId) {
        transferRepository.save(next, auditEventFactory.transition(previous, next, step, outcome, traceId));
        transactionEventPublisher.publish(next);
    }

    private void saveAndPublishTransportFailure(Transfer previous, Transfer next, SagaStep step, TraceId traceId) {
        transferRepository.save(next, auditEventFactory.transportFailure(previous, next, step, traceId));
        transactionEventPublisher.publish(next);
    }

    private static CreateTransferResult conflictingInstruction(TransactionId transactionId) {
        throw new IllegalArgumentException(
                "transactionId " + transactionId.value() + " is already associated with another transfer");
    }

    private static CreateTransferResult existingTransfer(CreateTransferCommand command, Transfer existing) {
        if (!existing.hasSameInstructionAs(command.sourceAccountId(), command.targetAccountId(), command.amount())) {
            return conflictingInstruction(command.transactionId());
        }
        return new CreateTransferResult.Existing(existing);
    }
}
