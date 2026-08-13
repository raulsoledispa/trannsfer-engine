package org.bank.orchestrator.infrastructure.event;

import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.operators.multi.processors.BroadcastProcessor;
import jakarta.enterprise.context.ApplicationScoped;
import org.bank.orchestrator.domain.TransactionEventPublisher;
import org.bank.orchestrator.domain.Transfer;

@ApplicationScoped
public class SseTransferEventPublisher implements TransactionEventPublisher {

    private final BroadcastProcessor<Transfer> events = BroadcastProcessor.create();

    @Override
    public void publish(Transfer transfer) {
        events.onNext(transfer);
    }

    public Multi<Transfer> stream() {
        return events;
    }
}
