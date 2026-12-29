package com.mivorashop.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "seller_payouts", indexes = {
    @Index(name = "idx_payout_seller", columnList = "sellerId")
})
public class SellerPayout {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long sellerId;

    @Column(nullable = false, precision = 12, scale = 2)
    public BigDecimal amount;

    @Column(length = 120)
    public String reference;

    @Column(nullable = false, length = 20)
    public String status = "PAID";

    @Column(length = 500)
    public String note;

    public Long processedBy;

    public LocalDateTime createdAt = LocalDateTime.now();

    public LocalDateTime paidAt;

    public SellerPayout() {}
}
