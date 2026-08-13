package org.bank.orchestrator.infrastructure.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Currency;
import org.bank.orchestrator.domain.AccountId;
import org.bank.orchestrator.domain.Money;
import org.bank.orchestrator.domain.TransactionId;
import org.bank.orchestrator.domain.Transfer;
import org.junit.jupiter.api.Test;

class SseTransferEventPublisherTest {

    @Test
    void givenAnActiveSubscriber_whenAPersistedTransferIsPublished_thenItReceivesTheTransfer() {
        SseTransferEventPublisher publisher = new SseTransferEventPublisher();
        Transfer transfer = Transfer.open(
                new TransactionId("sse-transfer"),
                new AccountId("source-account"),
                new AccountId("target-account"),
                new Money(new BigDecimal("10.00"), Currency.getInstance("USD")));

        var received = publisher.stream().select().first().toUni().subscribeAsCompletionStage();
        publisher.publish(transfer);

        assertThat(received.toCompletableFuture().orTimeout(1, java.util.concurrent.TimeUnit.SECONDS).join())
                .isSameAs(transfer);
    }
}
