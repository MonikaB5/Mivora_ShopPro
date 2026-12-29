package com.mivorashop.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "payment_transactions", indexes = {
    @Index(name = "idx_pay_tx_payment", columnList = "paymentId"),
    @Index(name = "idx_pay_tx_order", columnList = "orderId")
})
public class PaymentTransaction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public Long paymentId;

    @Column(nullable = false)
    public Long orderId;

    @Column(nullable = false, length = 30)
    public String transactionType;

    @Column(nullable = false, precision = 12, scale = 2)
    public BigDecimal amount;

    @Column(nullable = false, length = 30)
    public String status;

    @Column(length = 150)
    public String reference;

    @Column(length = 500)
    public String details;

    public LocalDateTime createdAt = LocalDateTime.now();

    public PaymentTransaction() {}

    public PaymentTransaction(Long paymentId, Long orderId, String transactionType,
                              BigDecimal amount, String status, String reference, String details) {
        this.paymentId = paymentId;
        this.orderId = orderId;
        this.transactionType = transactionType;
        this.amount = amount;
        this.status = status;
        this.reference = reference;
        this.details = details;
    }
}
