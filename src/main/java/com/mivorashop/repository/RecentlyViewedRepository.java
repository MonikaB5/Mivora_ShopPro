package com.mivorashop.repository;
import com.mivorashop.entity.RecentlyViewed;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface RecentlyViewedRepository extends JpaRepository<RecentlyViewed, Long> {
    List<RecentlyViewed> findByCustomerIdOrderByViewedAtDesc(Long customerId);
    Optional<RecentlyViewed> findByCustomerIdAndProductId(Long customerId, Long productId);
}
