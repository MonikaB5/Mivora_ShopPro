package com.mivorashop.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "recently_viewed", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"customerId", "productId"})
}, indexes = {
    @Index(name = "idx_recent_customer", columnList = "customerId")
})
public class RecentlyViewed {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long customerId;

    @Column(nullable = false)
    public Long productId;

    public LocalDateTime viewedAt = LocalDateTime.now();

    public RecentlyViewed() {}

    public RecentlyViewed(Long customerId, Long productId) {
        this.customerId = customerId;
        this.productId = productId;
        this.viewedAt = LocalDateTime.now();
    }
}
