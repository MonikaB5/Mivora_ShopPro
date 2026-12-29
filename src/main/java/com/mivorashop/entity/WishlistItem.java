package com.mivorashop.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "wishlist_items", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"customerId", "productId"})
}, indexes = {
    @Index(name = "idx_wishlist_customer", columnList = "customerId")
})
public class WishlistItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long customerId;

    @Column(nullable = false)
    public Long productId;

    public LocalDateTime createdAt = LocalDateTime.now();

    public WishlistItem() {}

    public WishlistItem(Long customerId, Long productId) {
        this.customerId = customerId;
        this.productId = productId;
    }
}
