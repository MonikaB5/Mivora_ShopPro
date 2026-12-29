package com.mivorashop.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "product_images", indexes = {
    @Index(name = "idx_prod_img_product", columnList = "productId")
})
public class ProductImage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long productId;

    @Column(nullable = false, length = 1000)
    public String imageUrl;

    @Column(length = 200)
    public String altText;

    public Integer sortOrder = 0;

    public Boolean isPrimary = false;

    public ProductImage() {}

    public ProductImage(Long productId, String imageUrl, String altText, Integer sortOrder, Boolean isPrimary) {
        this.productId = productId;
        this.imageUrl = imageUrl;
        this.altText = altText;
        this.sortOrder = sortOrder;
        this.isPrimary = isPrimary;
    }
}
