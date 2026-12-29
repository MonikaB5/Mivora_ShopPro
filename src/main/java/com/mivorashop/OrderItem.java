package com.mivorashop;
import java.math.BigDecimal;
import jakarta.persistence.*;
@Entity @Table(name="order_items")
public class OrderItem {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 public Long orderId;
 public Long subOrderId;
 public Long productId;
 public Long variantId;
 public Long sellerId;
 public String productName;
 @Column(length=60) public String selectedColor;
 @Column(length=40) public String selectedSize;
 public BigDecimal unitPrice;
 public Integer quantity;
 public BigDecimal lineTotal;
 @Column(precision=5, scale=2) public BigDecimal commissionRate;
 @Column(precision=12, scale=2) public BigDecimal commissionAmount;
 @Column(precision=12, scale=2) public BigDecimal sellerNetAmount;
 @Column(length=30) public String fulfillmentStatus="PENDING";
 public OrderItem() {}
}
