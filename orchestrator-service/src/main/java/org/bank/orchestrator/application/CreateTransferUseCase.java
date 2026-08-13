package org.bank.orchestrator.application;

import jakarta.enterprise.context.ApplicationScoped;
import org.bank.orchestrator.domain.ConfirmOutcome;
import org.bank.orchestrator.domain.CompensateOutcome;
import org.bank.orchestrator.domain.LedgerPort;
import org.bank.orchestrator.domain.ReserveOutcome;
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

    public CreateTransferUseCase(
            LedgerPort ledgerPort,
            TransferRepository transferRepository,
            TransactionEventPublisher transactionEventPublisher) {
        this.ledgerPort = ledgerPort;
        this.transferRepository = transferRepository;
        this.transactionEventPublisher = transactionEventPublisher;
    }

    public CreateTransferResult createTransfer(CreateTransferCommand command) {
        Transfer pending = Transfer.open(
                command.transactionId(),
                command.sourceAccountId(),
                command.targetAccountId(),
                command.amount());
        return switch (transferRepository.createIfAbsent(pending)) {
            case TransferCreation.Created ignored -> createNewTransfer(pending);
            case TransferCreation.AlreadyExists alreadyExists -> existingTransfer(command, alreadyExists.transfer());
        };
    }

    private CreateTransferResult createNewTransfer(Transfer pending) {
        transactionEventPublisher.publish(pending);

        ReserveOutcome reserveOutcome = ledgerPort.reserveFunds(
                pending.transactionId(), pending.sourceAccountId(), pending.targetAccountId(), pending.amount());
        return switch (reserveOutcome) {
            case ReserveOutcome.Reserved ignored -> confirm(pending.fundsReserved());
            case ReserveOutcome.InsufficientFunds ignored -> reject(pending);
            case ReserveOutcome.AccountNotFound ignored -> reject(pending);
        };
    }

    private CreateTransferResult confirm(Transfer reserved) {
        saveAndPublish(reserved);
        try {
            ConfirmOutcome confirmOutcome = ledgerPort.confirmTransaction(reserved.transactionId());
            return switch (confirmOutcome) {
                case ConfirmOutcome.Confirmed ignored -> complete(reserved);
                case ConfirmOutcome.NotReserved ignored -> compensate(reserved);
                case ConfirmOutcome.AccountNotFound ignored -> compensate(reserved);
            };
        } catch (LedgerTransportFailure ignored) {
            return compensate(reserved);
        }
    }

    private CreateTransferResult reject(Transfer pending) {
        Transfer rejected = pending.reservationRejected();
        saveAndPublish(rejected);
        return new CreateTransferResult.Rejected(rejected);
    }

    private CreateTransferResult complete(Transfer reserved) {
        Transfer completed = reserved.confirmed();
        saveAndPublish(completed);
        return new CreateTransferResult.Completed(completed);
    }

    private CreateTransferResult compensate(Transfer reserved) {
        try {
            CompensateOutcome compensateOutcome = ledgerPort.compensateTransaction(reserved.transactionId());
            return switch (compensateOutcome) {
                case CompensateOutcome.Compensated ignored -> cancelled(reserved);
                case CompensateOutcome.NothingToCompensate ignored -> cancelled(reserved);
            };
        } catch (LedgerTransportFailure ignored) {
            Transfer failed = reserved.compensationFailed();
            saveAndPublish(failed);
            return new CreateTransferResult.CompensationFailed(failed);
        }
    }

    private CreateTransferResult cancelled(Transfer reserved) {
        Transfer compensated = reserved.compensated();
        saveAndPublish(compensated);
        return new CreateTransferResult.CancelledCompensated(compensated);
    }

    private void saveAndPublish(Transfer transfer) {
        transferRepository.save(transfer);
        transactionEventPublisher.publish(transfer);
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
