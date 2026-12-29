package com.mivorashop.repository;
import com.mivorashop.entity.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {
    List<PaymentTransaction> findByOrderIdOrderByCreatedAtDesc(Long orderId);
    List<PaymentTransaction> findByPaymentIdOrderByCreatedAtDesc(Long paymentId);
    List<PaymentTransaction> findAllByOrderByCreatedAtDesc();
    boolean existsByReference(String reference);
}
