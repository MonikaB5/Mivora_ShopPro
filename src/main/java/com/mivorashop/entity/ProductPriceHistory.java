package com.mivorashop.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "product_price_history", indexes = {
    @Index(name = "idx_price_hist_product", columnList = "productId")
})
public class ProductPriceHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long productId;

    @Column(precision = 12, scale = 2)
    public BigDecimal oldPrice;

    @Column(nullable = false, precision = 12, scale = 2)
    public BigDecimal newPrice;

    @Column(precision = 5, scale = 2)
    public BigDecimal discountPercentage;

    public Long changedBy;

    public LocalDateTime changedAt = LocalDateTime.now();

    public ProductPriceHistory() {}

    public ProductPriceHistory(Long productId, BigDecimal oldPrice, BigDecimal newPrice,
                               BigDecimal discountPercentage, Long changedBy) {
        this.productId = productId;
        this.oldPrice = oldPrice;
        this.newPrice = newPrice;
        this.discountPercentage = discountPercentage;
        this.changedBy = changedBy;
    }
}
