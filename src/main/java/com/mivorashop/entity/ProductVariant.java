package com.mivorashop.entity;

import java.math.BigDecimal;
import jakarta.persistence.*;

@Entity
@Table(name = "product_variants", indexes = {
    @Index(name = "idx_prod_var_product", columnList = "productId")
})
public class ProductVariant {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long productId;

    @Column(length = 100)
    public String sku;

    @Column(length = 60)
    public String color;

    @Column(length = 40)
    public String size;

    @Column(length = 120)
    public String material;

    @Column(precision = 12, scale = 2)
    public BigDecimal price;

    @Column(nullable = false)
    public Integer stock = 0;

    public Integer reservedStock = 0;

    @Column(length = 1000)
    public String imageUrl;

    public Boolean active = true;

    @Version
    public Long version = 0L;

    public ProductVariant() {}
}
