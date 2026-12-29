package com.mivorashop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class CommissionPolicyTest {

    @Test
    void calculatesConfiguredRateAndRoundsToCurrencyPrecision() {
        CommissionPolicy policy = new CommissionPolicy(new BigDecimal("5"));

        assertEquals(new BigDecimal("0.10"),
                policy.amountFor(new BigDecimal("1.99")));
        assertEquals(new BigDecimal("5.00"),
                policy.amountFor(new BigDecimal("100.00")));
    }

    @Test
    void rejectsCommissionRatesOutsideZeroToOneHundred() {
        assertThrows(IllegalArgumentException.class,
                () -> new CommissionPolicy(new BigDecimal("-0.01")));
        assertThrows(IllegalArgumentException.class,
                () -> new CommissionPolicy(new BigDecimal("100.01")));
    }
}
