package com.Order.entity;

import java.util.List;
import java.util.UUID;

public record ReserveResponse(ReserveStatus status, List<String> info) {}

