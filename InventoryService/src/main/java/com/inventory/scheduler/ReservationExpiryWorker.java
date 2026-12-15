package com.inventory.scheduler;

import com.inventory.DTO.Request.ReserveStock;
import com.inventory.entity.ReleaseResult;
import com.inventory.service.InventoryService;
import com.inventory.service.impl.StockReservationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Har 1 sec ZSET dekhta hai: "kiska order-banne ka deadline nikal gaya?"
 * Phir har expired entry ke liye releaseIfPending() bulata hai.
 * Faisla (PENDING/ORDERED) Lua ke andar hota hai, yaha sirf loop + logging hai.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationExpiryWorker {

    private static final int BATCH_SIZE = 100;   // ek tick mein max itne
    private final InventoryService inventoryService;

    private final StockReservationService reservationService;

    @Scheduled(fixedDelayString = "${reservation.expiry.poll-ms:1000}")
    public void releaseExpiredReservations() {
        Set<String> expired = reservationService.findExpiredMembers(BATCH_SIZE);

        if (expired == null || expired.isEmpty()) return;

        for (String member : expired) {
            try {
                String[] parts = member.split(":", 3);      // "{userId}:{prodId}:{orderId}"
                UUID userId = UUID.fromString(parts[0]);
                UUID prodId = UUID.fromString(parts[1]);
                UUID orderId = UUID.fromString(parts[2]);

                Integer result = reservationService.releaseIfPending(userId, prodId,orderId);
                log.info("Expiry {} -> {}", member, result);
                if(result > 0){
                    inventoryService.reserveStock(ReserveStock.builder()
                                    .productId(prodId)
                                    .orderId(orderId.toString())
                                    .stock(result)
                                    .build());

                }

            } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException bad) {
                // member ka format hi galat hai: retry se kuch nahi hoga, hata do
                log.error("Bad ZSET member '{}', dropping it", member);
                reservationService.dropMember(member);

            } catch (Exception e) {
                // Redis down / timeout: member ZSET mein hi rehta hai, agle tick pe dobara try hoga
                log.error("Release failed for {}, will retry next tick", member, e);
            }
        }
    }
}