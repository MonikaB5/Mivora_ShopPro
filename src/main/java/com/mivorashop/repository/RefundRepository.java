package com.mivorashop.repository;
import com.mivorashop.entity.Refund;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface RefundRepository extends JpaRepository<Refund, Long> {
    List<Refund> findByOrderIdOrderByCreatedAtDesc(Long orderId);
    List<Refund> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
    List<Refund> findAllByOrderByCreatedAtDesc();
}
