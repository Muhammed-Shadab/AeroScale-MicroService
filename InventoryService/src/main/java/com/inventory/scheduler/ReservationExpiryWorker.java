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
        Set<String> expired;
        try {
            expired = reservationService.findExpiredMembers(BATCH_SIZE);
        } catch (Exception e) {
            // Redis down / timeout: nothing to process this tick, try again on the next one
            log.error("Could not read expired reservations from Redis, will retry next tick", e);
            return;
        }

        if (expired == null || expired.isEmpty()) return;

        for (String member : expired) {
            try {
                UUID orderId = UUID.fromString(member);

                Integer result = reservationService.releaseIfPending(orderId);
                //log.info("Expiry {} -> {}", member, result);
                if(result > 0){
                    if(!inventoryService.doesReservationExists(orderId)) {
                        reservationService.releaseForOrder(orderId);
                    }
                }

            } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException bad) {
                // member ka format hi galat hai: retry se kuch nahi hoga, hata do
                log.error("Bad ZSET member '{}', dropping it", member);
                try {
                    reservationService.dropMember(member);
                } catch (Exception dropFailure) {
                    log.error("Could not drop bad ZSET member '{}', will retry next tick", member, dropFailure);
                }

            } catch (Exception e) {
                // Redis down / timeout: member ZSET mein hi rehta hai, agle tick pe dobara try hoga
                log.error("Release failed for {}, will retry next tick", member, e);
            }
        }
    }
}