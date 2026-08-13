package org.bank.orchestrator.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Optional;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.Transfer;
import org.bank.orchestrator.domain.TransferRepository;
import org.bank.orchestrator.domain.TransferStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GetTransferUseCaseTest {

    private static final Currency USD = Currency.getInstance("USD");

    private TransferRepository transferRepository;
    private GetTransferUseCase useCase;

    @BeforeEach
    void setUp() {
        transferRepository = mock(TransferRepository.class);
        useCase = new GetTransferUseCase(transferRepository);
    }

    @Test
    void givenAnExistingTransactionId_whenGettingATransfer_thenItReturnsFound() {
        TransactionId transactionId = new TransactionId("txn-1");
        Transfer transfer = Transfer.reconstitute(
                transactionId,
                new AccountId("ACC-100"),
                new AccountId("ACC-200"),
                new Money(new BigDecimal("100.00"), USD),
                TransferStatus.COMPLETED);
        when(transferRepository.findBy(transactionId)).thenReturn(Optional.of(transfer));

        GetTransferResult result = useCase.getTransfer(transactionId);

        assertThat(result).isEqualTo(new GetTransferResult.Found(transfer));
        verify(transferRepository).findBy(transactionId);
    }

    @Test
    void givenAnUnknownTransactionId_whenGettingATransfer_thenItReturnsNotFound() {
        TransactionId transactionId = new TransactionId("txn-unknown");
        when(transferRepository.findBy(transactionId)).thenReturn(Optional.empty());

        GetTransferResult result = useCase.getTransfer(transactionId);

        assertThat(result).isEqualTo(new GetTransferResult.NotFound(transactionId));
    }
}
