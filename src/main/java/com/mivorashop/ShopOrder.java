package com.mivorashop;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import jakarta.persistence.*;
@Entity @Table(name="shop_orders")
public class ShopOrder {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 public String orderNumber;
 public Long customerId;
 public BigDecimal totalAmount;
 public BigDecimal subtotalAmount;
 public BigDecimal discountAmount=BigDecimal.ZERO;
 public BigDecimal deliveryCharge=BigDecimal.ZERO;
 @Column(length=60) public String couponCode;
 public BigDecimal commissionAmount=BigDecimal.ZERO;
 @Column(length=100) public String customerName;
 @Column(length=100) public String shippingName;
 @Column(length=20) public String shippingPhone;
 @Column(length=500) public String shippingAddress;
 @Column(length=100) public String shippingCity;
 @Column(length=100) public String shippingState;
 @Column(length=20) public String shippingPostalCode;
 @Column(length=80) public String shippingCountry="India";
 public String status;
 public String paymentMethod;
 public String paymentStatus;
 @Column(length=150) public String paymentReference;
 @Column(length=500) public String cancelReason;
 public LocalDateTime cancelledAt;
 public LocalDateTime createdAt=LocalDateTime.now();
 public ShopOrder() {}
}
