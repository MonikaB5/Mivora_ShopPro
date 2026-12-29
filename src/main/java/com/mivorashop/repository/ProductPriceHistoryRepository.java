package com.mivorashop.repository;
import com.mivorashop.entity.ProductPriceHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface ProductPriceHistoryRepository extends JpaRepository<ProductPriceHistory, Long> {
    List<ProductPriceHistory> findByProductIdOrderByChangedAtDesc(Long productId);
}
