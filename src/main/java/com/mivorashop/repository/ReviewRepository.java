package com.mivorashop.repository;
import com.mivorashop.entity.Review;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface ReviewRepository extends JpaRepository<Review, Long> {
    List<Review> findByProductIdOrderByCreatedAtDesc(Long productId);
    List<Review> findBySellerIdOrderByCreatedAtDesc(Long sellerId);
    Optional<Review> findByCustomerIdAndProductId(Long customerId, Long productId);
}
