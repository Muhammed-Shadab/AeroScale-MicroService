package com.Order.entity;

import java.util.UUID;

public record ReserveResponse(ReserveStatus status, UUID sellerId) {}

