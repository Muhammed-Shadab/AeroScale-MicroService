package com.inventory.service;


import com.inventory.DTO.Request.ReserveStock;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface InventoryService {

    /**
     * Called by the Order Module during checkout.
     * Temporarily locks stock for 5 minutes.
     */
    void reserveStock(ReserveStock stock);

    /**
     * Called by the Payment Module (future) upon successful transaction.
     * Converts a PENDING reservation to CONFIRMED and permanently deducts physical stock and locked stock.
     */
    void confirmStock(UUID orderId);

    /**
     * Called by a background Cron Job.
     * Sweeps the database for EXPIRED locks and returns the stock to the available pool.
     */
    void releaseExpiredReservations();

    /**
     * Called by the Order Module if a buyer explicitly clicks "Cancel Order" before paying.
     */
    void releaseStock(ReserveStock stock);

    /**
     * Called by the Product Module when a new item is listed.
     * Initializes the inventory ledger with 0 stock.
     */
    void initializeInventory(UUID productId, int Quantity);

    /**
     * Called when a seller adds new physical stock.
     * Increases the total stock in the warehouse.
     */
    void addStock(UUID productId, int additionalQuantity);

    int getStock(UUID productId);

    Map<UUID, List<Integer>> getTotalStockThatAdded(List<UUID> productList);

    boolean doesReservationExists(UUID orderId);
}