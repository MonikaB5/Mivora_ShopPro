package com.mivorashop.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "return_requests", indexes = {
    @Index(name = "idx_ret_order", columnList = "orderId"),
    @Index(name = "idx_ret_customer", columnList = "customerId"),
    @Index(name = "idx_ret_seller", columnList = "sellerId")
})
public class ReturnRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long orderId;

    @Column(length = 40)
    public String orderNumber;

    public Long subOrderId;

    public Long orderItemId;

    @Column(nullable = false)
    public Long customerId;

    public Long sellerId;

    @Column(nullable = false, length = 200)
    public String reason;

    @Column(length = 1500)
    public String description;

    @Column(nullable = false, length = 30)
    public String status = "REQUESTED";

    @Column(precision = 12, scale = 2)
    public BigDecimal refundAmount = BigDecimal.ZERO;

    @Column(length = 1000)
    public String adminNote;

    public LocalDateTime createdAt = LocalDateTime.now();

    public LocalDateTime updatedAt = LocalDateTime.now();

    public ReturnRequest() {}
}
