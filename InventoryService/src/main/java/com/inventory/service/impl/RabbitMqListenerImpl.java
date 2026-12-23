package com.inventory.service.impl;

import com.inventory.DTO.Request.ReserveStock;
import com.inventory.config.RabbitConfig;
import com.inventory.entity.InventoryReservation;
import com.inventory.entity.OutboxEvent;
import com.inventory.exception.OrderGotCancelled;
import com.inventory.exception.ReciptNotFoundException;
import com.inventory.exception.RedisException;
import com.inventory.repository.InventoryReservationRepository;
import com.inventory.repository.OutboxRepository;
import com.inventory.service.InventoryService;
import com.inventory.service.RabbitMqListener;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RabbitMqListenerImpl implements RabbitMqListener {

    private final StockReservationService stockReservationService;
    private final InventoryService inventoryService;
    private final InventoryReservationRepository reservationRepository;
    private final OutboxRepository outboxRepository;
    private final JsonMapper jsonMapper;

    @Override
    @RabbitListener(queues = RabbitConfig.CANCEL_ORDER)
    public void cancelOrder(ReserveStock stock) {
        stockReservationService.releaseForOrder(UUID.fromString(stock.getOrderId()));

        inventoryService.releaseStock(stock);
        //we have to restrict the payment here
    }

    @Override
    @RabbitListener(queues = RabbitConfig.ORDER_INTENT)
    public void markOrderInRedis(ReserveStock stockInfo) {
        try{
            stockReservationService.markOrdered(UUID.fromString(stockInfo.getOrderId()));
        }catch(ReciptNotFoundException e) {
            InventoryReservation reservation = InventoryReservation.builder()
                    .productId(stockInfo.getProductId())
                    .orderId(UUID.fromString(stockInfo.getOrderId()))
                    .quantityLocked(stockInfo.getStock())
                    .status(InventoryReservation.ReservationStatus.CANCELLED)
                    .expiresAt(Instant.now().plus(0, ChronoUnit.MINUTES))
                    .build();

            reservationRepository.save(reservation);
            return;
        }

        inventoryService.reserveStock(stockInfo);
    }

    @Override
    @RabbitListener(queues = RabbitConfig.PAYMENT_CONFIRMED)
    public void confirmOrder(UUID orderId) {
        int res = stockReservationService.markConfirmed(orderId);
        if(res == 0) {
            outboxRepository.save(
                    OutboxEvent.builder()
                            .orderId(orderId)
                            .payload(jsonMapper.writeValueAsString(orderId))
                            .queueName(RabbitConfig.ORDER_ACKNOWLEDGED)
                            .build());
            return;
        }else if(res == 2) return;

        inventoryService.confirmStock(orderId);

    }
}
