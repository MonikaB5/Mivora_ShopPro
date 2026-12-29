package com.mivorashop;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface CartRepository extends JpaRepository<CartItem,Long> {
 List<CartItem> findByCustomerId(Long customerId);
 Optional<CartItem> findByCustomerIdAndProductId(Long customerId,Long productId);
 void deleteByCustomerId(Long customerId);
}
