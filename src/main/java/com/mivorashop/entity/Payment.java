package com.mivorashop.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "payments", indexes = {
    @Index(name = "idx_payment_order", columnList = "orderId"),
    @Index(name = "idx_payment_customer", columnList = "customerId"),
    @Index(name = "idx_payment_idemp", columnList = "idempotencyKey")
})
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long orderId;

    @Column(length = 40)
    public String orderNumber;

    @Column(nullable = false)
    public Long customerId;

    @Column(nullable = false, length = 30)
    public String method;

    @Column(nullable = false, precision = 12, scale = 2)
    public BigDecimal amount;

    @Column(length = 10)
    public String currency = "INR";

    @Column(nullable = false, length = 30)
    public String status = "PENDING";

    @Column(length = 60)
    public String gatewayName;

    @Column(length = 120)
    public String gatewayOrderId;

    @Column(length = 120)
    public String gatewayPaymentId;

    @Column(length = 120)
    public String utrReference;

    @Column(length = 1000)
    public String qrImageUrl;

    @Column(length = 120)
    public String verifiedBy;

    public LocalDateTime verifiedAt;

    @Column(length = 500)
    public String failureReason;

    @Column(length = 120)
    public String idempotencyKey;

    public LocalDateTime createdAt = LocalDateTime.now();

    public LocalDateTime updatedAt = LocalDateTime.now();

    public Payment() {}
}
