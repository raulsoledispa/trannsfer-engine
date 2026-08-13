package org.bank.ledger.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Currency;
import org.junit.jupiter.api.Test;

class MoneyTest {

    private static final Currency USD = Currency.getInstance("USD");

    @Test
    void givenANegativeAmount_whenCreatingMoney_thenAnIllegalArgumentExceptionIsThrown() {
        assertThatThrownBy(() -> new Money(new BigDecimal("-0.01"), USD))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void givenTwoAmounts_whenAddingOrSubtracting_thenTheResultIsExactAtFixedScale() {
        Money tenCents = new Money(new BigDecimal("0.10"), USD);
        Money twentyCents = new Money(new BigDecimal("0.20"), USD);

        Money sum = tenCents.add(twentyCents);
        Money difference = twentyCents.subtract(tenCents);

        assertThat(sum.amount()).isEqualByComparingTo("0.30");
        assertThat(difference.amount()).isEqualByComparingTo("0.10");
    }

    @Test
    void givenAmountsInDifferentCurrencies_whenAddingOrSubtracting_thenAnIllegalArgumentExceptionIsThrown() {
        Money usd = new Money(new BigDecimal("10.00"), USD);
        Money eur = new Money(new BigDecimal("10.00"), Currency.getInstance("EUR"));

        assertThatThrownBy(() -> usd.add(eur)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> usd.subtract(eur)).isInstanceOf(IllegalArgumentException.class);
    }
}
