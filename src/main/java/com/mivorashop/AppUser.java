
package com.mivorashop;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "app_users")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false, length = 100)
    public String fullName;

    @Column(nullable = false, unique = true, length = 150)
    public String email;

    @Column(length = 20)
    public String phone;

    @Column(length = 500)
    public String deliveryAddress;

    @Column(nullable = false)
    public String passwordHash;

    @Column(nullable = false, length = 20)
    public String role;

    @Column(nullable = false, length = 20)
    public String status = "ACTIVE";

    // Seller business details
    @Column(length = 150)
    public String shopName;

    @Column(length = 500)
    public String shopAddress;

    @Column(length = 2000)
    public String businessDetails;

    @Column(length = 1000)
    public String businessDocument;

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

    public Boolean emailVerified = false;

    public LocalDateTime lastLoginAt;

    @Column(length = 500)
    public String suspendedReason;

    public LocalDateTime createdAt = LocalDateTime.now();

    protected AppUser() {}

    public AppUser(String n, String e, String p, String hash, String r) {
        fullName = n;
        email = e;
        phone = p;
        passwordHash = hash;
        role = r;
        status = "CUSTOMER".equals(r) ? "ACTIVE" : "PENDING";
    }
}
