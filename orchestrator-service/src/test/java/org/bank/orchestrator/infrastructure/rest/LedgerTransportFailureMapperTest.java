package org.bank.orchestrator.infrastructure.rest;

import static org.assertj.core.api.Assertions.assertThat;

import org.bank.orchestrator.application.LedgerTransportFailure;
import org.junit.jupiter.api.Test;

class LedgerTransportFailureMapperTest {

    @Test
    void givenALedgerTransportFailure_whenMappedToHttp_thenItReturnsAGenericServiceUnavailableResponse() {
        var response = new LedgerTransportFailureMapper().toResponse(new LedgerTransportFailure("connection refused"));

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(response.getEntity())
                .isEqualTo(new ApiError("The transaction cannot be processed at this time."));
    }
}
