
package com.mivorashop;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, length = 180)
    public String name;

    @Column(length = 2000)
    public String description;

    @Column(nullable = false, precision = 12, scale = 2)
    public BigDecimal price;

    @Column(nullable = false)
    public Integer stock;

    public String imageUrl;
    public String brand;
    public Long sellerId;
    public Long categoryId;

    @Column(length = 100)
    public String sku;

    @Column(precision = 12, scale = 2)
    public BigDecimal originalPrice;

    @Column(precision = 5, scale = 2)
    public BigDecimal discountPercentage = BigDecimal.ZERO;

    public Integer lowStockThreshold = 5;

    public Integer reservedStock = 0;

    @Column(length = 100)
    public String color;

    @Column(length = 100)
    public String size;

    @Column(length = 150)
    public String material;

    @Column(length = 100)
    public String fit;

    @Column(length = 120)
    public String fabric;

    @Column(length = 150)
    public String design;

    @Column(name = "product_length", length = 80)
    public String productLength;

    @Column(length = 120)
    public String occasion;

    @Column(length = 3000)
    public String specificationsJson;

    @Column(length = 500)
    public String returnPolicy = "7-day easy return & exchange for unused items in original packaging.";

    @Column(length = 500)
    public String deliveryInfo = "Standard delivery in 3–5 business days. Free shipping on orders above ₹999.";

    @Column(length = 20)
    public String approvalStatus = "APPROVED";

    public Boolean featured = false;

    public Boolean trending = false;

    public Long viewCount = 0L;

    public Long soldCount = 0L;

    @Column(precision = 3, scale = 2)
    public BigDecimal ratingAvg = BigDecimal.ZERO;

    public Integer reviewCount = 0;

    @Version
    public Long version = 0L;

    public String status = "ACTIVE";

    public LocalDateTime createdAt = LocalDateTime.now();

    public Product() {}
}
