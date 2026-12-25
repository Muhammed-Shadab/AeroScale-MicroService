package com.Auth.SellerModule.Repository;


import com.Auth.SellerModule.Entity.Seller;
import io.lettuce.core.dynamic.annotation.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Repository
public interface SellerRepository extends JpaRepository<Seller, UUID> {

    @Modifying
    @Query("""
    UPDATE Seller s
    SET s.totalRevenew = s.totalRevenew + :price,
        s.totalOrdersFullFilled = s.totalOrdersFullFilled + :count,
        s.updatedAt = :now
    WHERE s.id = :sellerId
    """)
    int updateSellerStats(
            @Param("sellerId") UUID sellerId,
            @Param("price") BigDecimal price,
            @Param("count") Integer count,
            @Param("now") Instant now
    );

}
