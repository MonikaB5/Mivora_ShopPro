package com.mivorashop.repository;
import com.mivorashop.entity.SellerPayout;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface SellerPayoutRepository extends JpaRepository<SellerPayout, Long> {
    List<SellerPayout> findBySellerIdOrderByCreatedAtDesc(Long sellerId);
    List<SellerPayout> findAllByOrderByCreatedAtDesc();
}
