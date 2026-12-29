package com.mivorashop.repository;
import com.mivorashop.entity.SupportTicket;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface SupportTicketRepository extends JpaRepository<SupportTicket, Long> {
    List<SupportTicket> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<SupportTicket> findBySellerIdOrderByCreatedAtDesc(Long sellerId);
    List<SupportTicket> findAllByOrderByCreatedAtDesc();
}
