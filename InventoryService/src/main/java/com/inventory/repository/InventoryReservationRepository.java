package com.inventory.repository;

import com.inventory.entity.InventoryReservation;
import io.lettuce.core.dynamic.annotation.Param;
import jakarta.transaction.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, UUID> {

    // Used by our cron job to find locks that timed out
    List<InventoryReservation> findByStatusAndExpiresAtBefore(
            InventoryReservation.ReservationStatus status, Instant time);

    // Used for our idempotency check
    Optional<InventoryReservation> findByOrderIdAndProductId(UUID orderId, UUID productId);

    Optional<InventoryReservation> findByOrderIdAndStatus(UUID orderId, InventoryReservation.ReservationStatus status);

    boolean existsByOrderId(UUID orderId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Transactional
    @Query(value = """
    WITH expired_res AS (
        UPDATE inventory_reservation
        SET status = 'EXPIRED',
            updated_at = NOW()
        WHERE id = :reservationId
          AND status = 'PENDING'
        RETURNING product_id, quantity_locked
    )
    UPDATE inventory i
    SET locked_stock = i.locked_stock - er.quantity_locked,
        updated_at = NOW()
    FROM expired_res er
    WHERE i.product_id = er.product_id
    """, nativeQuery = true)
    int expireReservationAndReleaseStock(@Param("reservationId") UUID reservationId);



    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE inventory_reservation
            SET status = 'CANCELLED',
                updated_at = CURRENT_TIMESTAMP
            WHERE id = :reservationId
              AND status = 'PENDING'
            """, nativeQuery = true)
    int markCancelledIfPending(@Param("reservationId") UUID reservationId);

    Optional<InventoryReservation> findByOrderId(UUID orderId);
}