package com.mivorashop.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "product_alerts", indexes = {
    @Index(name = "idx_alert_product", columnList = "productId"),
    @Index(name = "idx_alert_customer", columnList = "customerId")
})
public class ProductAlert {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long customerId;

    @Column(nullable = false)
    public Long productId;

    @Column(nullable = false, length = 30)
    public String alertType; // PRICE_DROP or BACK_IN_STOCK

    @Column(precision = 12, scale = 2)
    public BigDecimal targetPrice;

    public Boolean triggered = false;

    public LocalDateTime createdAt = LocalDateTime.now();

    public LocalDateTime triggeredAt;

    public ProductAlert() {}
}
