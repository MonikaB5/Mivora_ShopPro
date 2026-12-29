
package com.mivorashop;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ProductRepository
        extends JpaRepository<Product, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.id = :id")
    Optional<Product> findByIdForUpdate(@Param("id") Long id);

    List<Product> findAllBySellerId(Long sellerId);

    List<Product> findByStatusOrderByCreatedAtDesc(String status);

    List<Product> findBySellerIdOrderByCreatedAtDesc(Long sellerId);

    long countBySellerId(Long sellerId);

    long countBySellerIdAndStatus(Long sellerId, String status);

    long countByCategoryId(Long categoryId);

    List<Product> findBySellerIdAndStockLessThanEqual(Long sellerId, Integer stock);

    List<Product> findByStatusAndFeaturedTrueOrderByCreatedAtDesc(String status);

    List<Product> findByStatusAndTrendingTrueOrderBySoldCountDesc(String status);

    Optional<Product> findBySku(String sku);
}