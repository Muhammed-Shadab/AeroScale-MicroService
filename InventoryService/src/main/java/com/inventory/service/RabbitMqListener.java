package com.inventory.service;

import com.inventory.DTO.Request.ReserveStock;


import java.util.UUID;


public interface RabbitMqListener {

    public void cancelOrder(ReserveStock stock);
    public void markOrderInRedis(ReserveStock stockInfo);
    public void confirmOrder(UUID orderId);
}
