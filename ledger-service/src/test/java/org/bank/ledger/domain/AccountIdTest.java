package org.bank.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class AccountIdTest {

    @Test
    void givenAccountIdsInAnyOrder_whenSorting_thenTheyOrderDeterministicallyByValue() {
        AccountId acc200 = new AccountId("ACC-200");
        AccountId acc100 = new AccountId("ACC-100");

        List<AccountId> sorted = List.of(acc200, acc100).stream().sorted().toList();

        assertThat(sorted).containsExactly(acc100, acc200);
    }

    @Test
    void givenABlankOrNullValue_whenCreatingAnAccountId_thenAnIllegalArgumentExceptionIsThrown() {
        assertThatThrownBy(() -> new AccountId(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AccountId(null)).isInstanceOf(IllegalArgumentException.class);
    }
}
