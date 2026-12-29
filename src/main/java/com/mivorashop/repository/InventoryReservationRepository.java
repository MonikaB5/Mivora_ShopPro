package com.mivorashop.repository;
import com.mivorashop.entity.InventoryReservation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;
public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, Long> {
    List<InventoryReservation> findByOrderIdAndStatus(Long orderId, String status);
    List<InventoryReservation> findByStatusAndExpiresAtBefore(String status, LocalDateTime before);
}
