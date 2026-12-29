package com.mivorashop.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "inventory_history", indexes = {
    @Index(name = "idx_inv_hist_product", columnList = "productId"),
    @Index(name = "idx_inv_hist_seller", columnList = "sellerId")
})
public class InventoryHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long productId;

    public Long variantId;

    @Column(nullable = false)
    public Long sellerId;

    @Column(nullable = false, length = 30)
    public String changeType;

    @Column(nullable = false)
    public Integer quantityDelta;

    public Integer stockBefore;

    public Integer stockAfter;

    @Column(length = 40)
    public String referenceOrderNumber;

    @Column(length = 400)
    public String note;

    public Long actorId;

    public LocalDateTime createdAt = LocalDateTime.now();

    public InventoryHistory() {}
}
