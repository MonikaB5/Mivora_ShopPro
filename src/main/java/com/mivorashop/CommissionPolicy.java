package com.mivorashop;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class CommissionPolicy {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final BigDecimal rate;

    public CommissionPolicy(
            @Value("${marketplace.commission-rate:5}") BigDecimal rate) {
        if (rate.compareTo(BigDecimal.ZERO) < 0
                || rate.compareTo(ONE_HUNDRED) > 0) {
            throw new IllegalArgumentException(
                    "Marketplace commission rate must be between 0 and 100");
        }
        this.rate = rate;
    }

    public BigDecimal rate() {
        return rate;
    }

    public BigDecimal amountFor(BigDecimal salesAmount) {
        return salesAmount.multiply(rate)
                .divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP);
    }
}
