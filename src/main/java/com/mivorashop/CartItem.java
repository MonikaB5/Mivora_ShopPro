package com.mivorashop;
import jakarta.persistence.*;
@Entity @Table(name="cart_items",uniqueConstraints=@UniqueConstraint(columnNames={"customerId","productId"}))
public class CartItem {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 public Long customerId;
 public Long productId;
 public Integer quantity;
 public Long variantId;
 @Column(length=60) public String selectedColor;
 @Column(length=40) public String selectedSize;
 protected CartItem() {}
 public CartItem(Long c,Long p,Integer q){customerId=c;productId=p;quantity=q;}
}
