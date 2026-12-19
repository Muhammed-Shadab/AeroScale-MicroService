package com.inventory.service.impl;

import com.inventory.DTO.Request.ReserveStock;
import com.inventory.config.RabbitConfig;
import com.inventory.service.InventoryService;
import com.inventory.service.RabbitMqListener;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RabbitMqListenerImpl implements RabbitMqListener {

    private final StockReservationService stockReservationService;
    private final InventoryService inventoryService;

    @Override
    @RabbitListener(queues = RabbitConfig.CANCEL_ORDER)
    public void cancelOrder(UUID orderId) {
        stockReservationService.releaseForOrder(orderId);

        inventoryService.releaseStock(orderId);
        //we have to restrict the payment here
    }

    @Override
    @RabbitListener(queues = RabbitConfig.ORDER_INTENT)
    public void markOrderInRedis(ReserveStock stockInfo) {

        stockReservationService.markOrdered(UUID.fromString(stockInfo.getOrderId()));


        inventoryService.reserveStock(stockInfo);
    }

    @Override
    @RabbitListener(queues = RabbitConfig.PAYMENT_CONFIRMED)
    public void confirmOrder(UUID orderId) {
        inventoryService.confirmStock(orderId);
        stockReservationService.markConfirmed(orderId);
    }
}
