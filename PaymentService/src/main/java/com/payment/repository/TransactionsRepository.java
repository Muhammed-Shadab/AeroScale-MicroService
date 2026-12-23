package com.payment.repository;

import com.payment.Entity.Transactions;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface TransactionsRepository extends JpaRepository<Transactions, UUID> {

    Optional<Transactions> findByOrderId(UUID orderId);

    Optional<Transactions> findByRazorpayOrderId(String razorpayOrderId);

    // Race ka solution: check aur update EK hi SQL statement mein.
    // Return 1 = is call ne COMPLETED kiya, 0 = koi aur pehle hi kar chuka
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Transactions t
            SET t.status = :completed, t.paymentId = :paymentId, t.signature = :signature
            WHERE t.id = :id AND t.status <> :completed
            """)
    int markCompleted(@Param("id") UUID id,
                      @Param("paymentId") String paymentId,
                      @Param("signature") String signature,
                      @Param("completed") Transactions.Status completed);
}