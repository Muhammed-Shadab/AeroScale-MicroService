package com.inventory.service.impl;

import com.inventory.entity.InventoryReservation;
import com.inventory.repository.InventoryRepository;
import com.inventory.repository.InventoryReservationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TransactionalService {


    private final InventoryReservationRepository reservationRepository;
    private final InventoryRepository inventoryRepository;

    @Transactional
    public void reduceStock(InventoryReservation reservation) {
        int transitioned = reservationRepository.markCancelledIfPending(reservation.getId());
        if (transitioned == 1) {
            int decremented = inventoryRepository.releaseLockedStock(
                    reservation.getProductId(),
                    reservation.getQuantityLocked()
            );

            if (decremented != 1) {

                // Throwing rolls back the status transition and every prior release
                // in this order transaction. No Math.max(0, ...) masking.
                throw new IllegalStateException(
                        "Cannot release locked stock: counter is lower than reservation quantity. "
                                + "order=" + reservation.getOrderId()
                                + ", product=" + reservation.getProductId()
                                + ", quantity=" + reservation.getQuantityLocked()
                );
            }
            else System.out.println("properly Cancelled bro!!!!!!");
        }else throw new IllegalStateException("Cannot Release the stock bcz its not in pending state");
    }

}
