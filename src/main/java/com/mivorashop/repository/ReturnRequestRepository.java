package com.mivorashop.repository;
import com.mivorashop.entity.ReturnRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {
    List<ReturnRequest> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
    List<ReturnRequest> findBySellerIdOrderByCreatedAtDesc(Long sellerId);
    List<ReturnRequest> findByOrderIdOrderByCreatedAtDesc(Long orderId);
    List<ReturnRequest> findAllByOrderByCreatedAtDesc();
}
