package org.bank.ledger.infrastructure.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Currency;
import org.bank.contracts.ledger.v1.Money;
import org.bank.contracts.ledger.v1.ReserveFundsRequest;
import org.bank.contracts.ledger.v1.ReserveFundsResponse;
import org.bank.ledger.domain.Account;
import org.bank.ledger.domain.AccountId;
import org.bank.ledger.domain.ConfirmResult;
import org.bank.ledger.domain.ReleaseResult;
import org.bank.ledger.domain.ReserveResult;
import org.bank.ledger.domain.TransactionId;
import org.junit.jupiter.api.Test;

class LedgerProtoMapperTest {

    private static final Currency USD = Currency.getInstance("USD");

    @Test
    void givenAReservedResult_whenMappingToProto_thenTheReservedOneofContainsBalances() {
        Account account = Account.open(new AccountId("ACC-100"), usd("100.00"));
        ReserveResult result = new ReserveResult.Reserved(account, new TransactionId("txn-1"), usd("25.00"));

        ReserveFundsResponse response = LedgerProtoMapper.toResponse(result);

        assertThat(response.getOutcomeCase()).isEqualTo(ReserveFundsResponse.OutcomeCase.RESERVED);
        assertThat(response.getReserved().getTransactionId()).isEqualTo("txn-1");
        assertThat(response.getReserved().getReservedAmount().getAmount()).isEqualTo("25.00");
        assertThat(response.getReserved().getAvailableBalance().getAmount()).isEqualTo("100.00");
    }

    @Test
    void givenBusinessRejections_whenMappingToProto_thenEachUsesItsDeclaredOneof() {
        ReserveFundsResponse insufficient = LedgerProtoMapper.toResponse(
                new ReserveResult.InsufficientFunds(usd("50.00"), usd("100.00")));
        ReserveFundsResponse missing = LedgerProtoMapper.toResponse(new ReserveResult.AccountNotFound(new AccountId("ACC-404")));

        assertThat(insufficient.getOutcomeCase()).isEqualTo(ReserveFundsResponse.OutcomeCase.INSUFFICIENT_FUNDS);
        assertThat(missing.getOutcomeCase()).isEqualTo(ReserveFundsResponse.OutcomeCase.ACCOUNT_NOT_FOUND);
        assertThat(LedgerProtoMapper.toResponse(new ConfirmResult.NotReserved(new TransactionId("txn-2")))
                        .getNotReserved()
                        .getCurrentState())
                .isEqualTo("NOT_RESERVED");
        assertThat(LedgerProtoMapper.toResponse(new ReleaseResult.NothingToRelease(new TransactionId("txn-3")))
                        .getOutcomeCase()
                        .name())
                .isEqualTo("NOTHING_TO_COMPENSATE");
    }

    @Test
    void givenMalformedWireMoney_whenMappingToCommand_thenItIsRejectedAtTheBoundary() {
        ReserveFundsRequest request = ReserveFundsRequest.newBuilder()
                .setTransactionId("txn-1")
                .setSourceAccountId("ACC-100")
                .setTargetAccountId("ACC-200")
                .setAmount(Money.newBuilder().setAmount("not-money").setCurrency("USD").build())
                .build();

        assertThatThrownBy(() -> LedgerProtoMapper.toCommand(request)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void givenAZeroWireAmount_whenMappingToCommand_thenItIsRejectedAtTheBoundary() {
        ReserveFundsRequest request = ReserveFundsRequest.newBuilder()
                .setTransactionId("txn-zero")
                .setSourceAccountId("ACC-100")
                .setTargetAccountId("ACC-200")
                .setAmount(Money.newBuilder().setAmount("0.00").setCurrency("USD").build())
                .build();

        assertThatThrownBy(() -> LedgerProtoMapper.toCommand(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("amount must be greater than zero");
    }

    private static org.bank.ledger.domain.Money usd(String amount) {
        return new org.bank.ledger.domain.Money(new BigDecimal(amount), USD);
    }
}
