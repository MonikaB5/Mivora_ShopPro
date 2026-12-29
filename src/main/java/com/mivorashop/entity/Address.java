package com.mivorashop.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "addresses", indexes = {
    @Index(name = "idx_addr_customer", columnList = "customerId")
})
public class Address {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long customerId;

    @Column(length = 60)
    public String label = "Home";

    @Column(nullable = false, length = 100)
    public String recipientName;

    @Column(nullable = false, length = 20)
    public String phone;

    @Column(nullable = false, length = 500)
    public String streetAddress;

    @Column(nullable = false, length = 100)
    public String city;

    @Column(nullable = false, length = 100)
    public String state;

    @Column(nullable = false, length = 20)
    public String postalCode;

    @Column(length = 80)
    public String country = "India";

    public Boolean isDefault = false;

    public LocalDateTime createdAt = LocalDateTime.now();

    public Address() {}
}
