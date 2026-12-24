package com.inventory.kafka;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Builder
public record OrderCompletedEvent(String orderId, String product,int quantity) {
}
