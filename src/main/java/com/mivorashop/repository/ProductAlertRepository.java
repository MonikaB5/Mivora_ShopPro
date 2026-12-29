package com.mivorashop.repository;
import com.mivorashop.entity.ProductAlert;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ProductAlertRepository extends JpaRepository<ProductAlert, Long> {
    List<ProductAlert> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
    List<ProductAlert> findByProductIdAndTriggeredFalse(Long productId);
    List<ProductAlert> findByProductIdAndAlertTypeAndTriggeredFalse(Long productId, String alertType);
}
