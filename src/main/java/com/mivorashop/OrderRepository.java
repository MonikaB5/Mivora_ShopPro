package com.mivorashop;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
public interface OrderRepository extends JpaRepository<ShopOrder,Long> {
 List<ShopOrder> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
 long countByCustomerId(Long customerId);
}
