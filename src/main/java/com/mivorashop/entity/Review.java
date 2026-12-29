package com.mivorashop.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "reviews", indexes = {
    @Index(name = "idx_review_product", columnList = "productId"),
    @Index(name = "idx_review_seller", columnList = "sellerId"),
    @Index(name = "idx_review_customer", columnList = "customerId")
})
public class Review {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long productId;

    @Column(nullable = false)
    public Long sellerId;

    @Column(nullable = false)
    public Long customerId;

    @Column(length = 120)
    public String customerName;

    public Long orderId;

    @Column(nullable = false)
    public Integer rating;

    public Integer sellerRating;

    @Column(length = 180)
    public String title;

    @Column(length = 2000)
    public String comment;

    public Boolean verifiedPurchase = false;

    public LocalDateTime createdAt = LocalDateTime.now();

    public Review() {}
}
