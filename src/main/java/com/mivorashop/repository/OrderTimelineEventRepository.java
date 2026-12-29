package com.mivorashop.repository;
import com.mivorashop.entity.OrderTimelineEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface OrderTimelineEventRepository extends JpaRepository<OrderTimelineEvent, Long> {
    List<OrderTimelineEvent> findByOrderIdOrderByCreatedAtAscIdAsc(Long orderId);
    List<OrderTimelineEvent> findBySubOrderIdOrderByCreatedAtAscIdAsc(Long subOrderId);
}
