package com.mivorashop.repository;
import com.mivorashop.entity.InventoryHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface InventoryHistoryRepository extends JpaRepository<InventoryHistory, Long> {
    List<InventoryHistory> findByProductIdOrderByCreatedAtDesc(Long productId);
    List<InventoryHistory> findBySellerIdOrderByCreatedAtDesc(Long sellerId);
}
