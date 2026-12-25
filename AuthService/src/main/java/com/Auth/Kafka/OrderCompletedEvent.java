package com.Auth.Kafka;

import lombok.Builder;

@Builder
public record OrderCompletedEvent(String orderId, String product, int quantity) {
}
