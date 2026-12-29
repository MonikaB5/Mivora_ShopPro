package com.mivorashop.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "refunds", indexes = {
    @Index(name = "idx_refund_order", columnList = "orderId"),
    @Index(name = "idx_refund_customer", columnList = "customerId")
})
public class Refund {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public Long returnRequestId;

    @Column(nullable = false)
    public Long orderId;

    public Long paymentId;

    @Column(nullable = false)
    public Long customerId;

    public Long sellerId;

    @Column(nullable = false, precision = 12, scale = 2)
    public BigDecimal amount;

    @Column(length = 300)
    public String reason;

    @Column(nullable = false, length = 30)
    public String status = "PROCESSED";

    @Column(length = 120)
    public String reference;

    @Column(length = 120)
    public String processedBy;

    public LocalDateTime processedAt;

    public LocalDateTime createdAt = LocalDateTime.now();

    public Refund() {}
}
