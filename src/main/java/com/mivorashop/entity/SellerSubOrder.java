package com.mivorashop.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "seller_suborders", indexes = {
    @Index(name = "idx_suborder_order", columnList = "orderId"),
    @Index(name = "idx_suborder_seller", columnList = "sellerId"),
    @Index(name = "idx_suborder_customer", columnList = "customerId")
})
public class SellerSubOrder {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long orderId;

    @Column(length = 40)
    public String orderNumber;

    @Column(unique = true, length = 50)
    public String subOrderNumber;

    @Column(nullable = false)
    public Long sellerId;

    @Column(nullable = false)
    public Long customerId;

    @Column(nullable = false, precision = 12, scale = 2)
    public BigDecimal subtotalAmount = BigDecimal.ZERO;

    @Column(precision = 5, scale = 2)
    public BigDecimal commissionRate = BigDecimal.ZERO;

    @Column(precision = 12, scale = 2)
    public BigDecimal commissionAmount = BigDecimal.ZERO;

    @Column(precision = 12, scale = 2)
    public BigDecimal sellerEarnings = BigDecimal.ZERO;

    @Column(precision = 12, scale = 2)
    public BigDecimal refundAmount = BigDecimal.ZERO;

    @Column(nullable = false, length = 30)
    public String status = "PENDING";

    @Column(length = 120)
    public String trackingNumber;

    @Column(length = 120)
    public String courierName;

    @Column(length = 100)
    public String shippingCity;

    @Column(length = 100)
    public String shippingState;

    public LocalDateTime estimatedDelivery;

    public LocalDateTime createdAt = LocalDateTime.now();

    public LocalDateTime updatedAt = LocalDateTime.now();

    public SellerSubOrder() {}
}
