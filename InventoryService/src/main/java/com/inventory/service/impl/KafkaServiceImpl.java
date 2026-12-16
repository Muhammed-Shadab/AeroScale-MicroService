package com.inventory.service.impl;

import com.inventory.DTO.Request.ReserveStock;
import com.inventory.service.InventoryService;
import com.inventory.service.KafkaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class KafkaServiceImpl implements KafkaService {

    private final StockReservationService stockReservationService;
    private final InventoryService inventoryService;

    @Override
    public void cancelOrder(UUID orderId) {
        stockReservationService.releaseForOrder(orderId);

        inventoryService.releaseStock(orderId);
    }

    @Override
    public void markOrderInRedis(ReserveStock stockInfo) {

        stockReservationService.markOrdered(UUID.fromString(stockInfo.getOrderId()));

        inventoryService.reserveStock(stockInfo);
    }
}
