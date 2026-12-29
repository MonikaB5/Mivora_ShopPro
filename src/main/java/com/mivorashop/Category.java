package com.mivorashop;
import jakarta.persistence.*;
@Entity @Table(name="categories")
public class Category {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false,unique=true,length=100) public String name;
 public String description;
 public Boolean active=true;
 @Column(length=120) public String slug;
 @Column(length=1000) public String specTemplate;
 @Column(length=50) public String icon;
 protected Category() {}
 public Category(String n,String d){name=n;description=d;active=true;slug=n.toLowerCase().replaceAll("[^a-z0-9]+","-").replaceAll("^-|-$","");}
}
