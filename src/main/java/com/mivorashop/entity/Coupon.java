package com.mivorashop.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "coupons", indexes = {
    @Index(name = "idx_coupon_code", columnList = "code", unique = true)
})
public class Coupon {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, unique = true, length = 60)
    public String code;

    @Column(length = 300)
    public String description;

    @Column(nullable = false, length = 20)
    public String discountType = "PERCENT";

    @Column(nullable = false, precision = 12, scale = 2)
    public BigDecimal discountValue;

    @Column(precision = 12, scale = 2)
    public BigDecimal minOrderAmount = BigDecimal.ZERO;

    @Column(precision = 12, scale = 2)
    public BigDecimal maxDiscountAmount;

    public Integer usageLimit;

    public Integer usedCount = 0;

    public Long categoryId;

    public LocalDateTime startsAt;

    public LocalDateTime expiresAt;

    public Boolean active = true;

    public LocalDateTime createdAt = LocalDateTime.now();

    public Coupon() {}
}
