package org.bank.orchestrator.application;

import jakarta.enterprise.context.ApplicationScoped;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.TransferRepository;

@ApplicationScoped
public class GetTransferUseCase {

    private final TransferRepository transferRepository;

    public GetTransferUseCase(TransferRepository transferRepository) {
        this.transferRepository = transferRepository;
    }

    public GetTransferResult getTransfer(TransactionId transactionId) {
        return transferRepository
                .findBy(transactionId)
                .<GetTransferResult>map(GetTransferResult.Found::new)
                .orElseGet(() -> new GetTransferResult.NotFound(transactionId));
    }
}
