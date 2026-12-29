
package com.mivorashop;

import jakarta.persistence.*;

@Entity
@Table(name = "seller_profiles")
public class SellerProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public Long userId;

    public String mobileNumber;

    public String shopName;

    public String shopAddress;

    public String businessDetails;

    public String businessDocument;

    public String approvalStatus = "PENDING";

    @Column(length = 150)
    public String businessName;

    @Column(length = 100)
    public String city;

    @Column(length = 100)
    public String state;

    @Column(length = 20)
    public String postalCode;

    @Column(length = 80)
    public String country = "India";

    @Column(precision = 5, scale = 2)
    public java.math.BigDecimal commissionRateOverride;

    @Column(precision = 3, scale = 2)
    public java.math.BigDecimal ratingAvg = java.math.BigDecimal.ZERO;

    public Integer totalRatings = 0;

    @Column(precision = 5, scale = 2)
    public java.math.BigDecimal performanceScore = java.math.BigDecimal.valueOf(100);

    public java.time.LocalDateTime updatedAt = java.time.LocalDateTime.now();

    public SellerProfile() {}
}

