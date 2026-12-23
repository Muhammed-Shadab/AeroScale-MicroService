package com.inventory.kafka;

import lombok.Builder;
import lombok.Data;

@Builder
public record OrderCompletedEvent(String orderId, String product, int quantity) {
}
