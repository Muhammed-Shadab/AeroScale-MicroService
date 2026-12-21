package com.inventory.repository;

import com.inventory.entity.Inventory;
import io.lettuce.core.dynamic.annotation.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;


@Repository
public interface InventoryRepository extends JpaRepository<Inventory, UUID> {
    Optional<Inventory> findByProductId(UUID productId);
    List<Inventory> findByProductIdIn(Collection<UUID> productIds); //12 prod...no n+1

    @Modifying
    @Query(value = """
        UPDATE inventory_reservation
        SET status = 'CONFIRMED',
        updated_at = CURRENT_TIMESTAMP
        WHERE id = :id
        AND status = 'PENDING'
    """, nativeQuery = true)
    int confirmStock(@Param("id") UUID id);

    @Modifying
    @Query(value = """
    UPDATE inventory
    SET locked_stock = locked_stock - :quantity,
        total_stock = total_stock - :quantity,
        updated_at = CURRENT_TIMESTAMP
    WHERE product_id = :productId
      AND locked_stock >= :quantity
      AND total_stock >= :quantity
    """, nativeQuery = true)
    int reduceStock(
            @Param("productId") UUID productId,
            @Param("quantity") Integer quantity
    );


    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE inventory
            SET locked_stock = locked_stock + :quantity,
                updated_at = CURRENT_TIMESTAMP
            WHERE product_id = :productId
              AND :quantity > 0
              AND locked_stock >= 0
              AND total_stock - locked_stock >= :quantity
            """, nativeQuery = true)
    int lockStock(
            @Param("productId") UUID productId,
            @Param("quantity") Integer quantity
    );

    /** Atomically returns a pending reservation's quantity to available stock. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE inventory
            SET locked_stock = locked_stock - :quantity,
                updated_at = CURRENT_TIMESTAMP
            WHERE product_id = :productId
              AND :quantity > 0
              AND locked_stock >= :quantity
            """, nativeQuery = true)
    int releaseLockedStock(
            @Param("productId") UUID productId,
            @Param("quantity") Integer quantity
    );
}