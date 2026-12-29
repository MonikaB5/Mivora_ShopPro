package com.mivorashop.repository;
import com.mivorashop.entity.SellerSubOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface SellerSubOrderRepository extends JpaRepository<SellerSubOrder, Long> {
    List<SellerSubOrder> findByOrderIdOrderByIdAsc(Long orderId);
    List<SellerSubOrder> findBySellerIdOrderByCreatedAtDesc(Long sellerId);
    List<SellerSubOrder> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
    Optional<SellerSubOrder> findByOrderIdAndSellerId(Long orderId, Long sellerId);
}
