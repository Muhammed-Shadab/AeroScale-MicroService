package com.Order.service.impl;

import com.Order.entity.ReserveResponse;
import com.Order.entity.ReserveStatus;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class StockReservationService {

    private final StringRedisTemplate redis;
    private final DefaultRedisScript<List> reserveScript;

    public StockReservationService(StringRedisTemplate redis) {
        this.redis = redis;
        this.reserveScript = new DefaultRedisScript<>();
        this.reserveScript.setLocation(new ClassPathResource("scripts/reserve_stock.lua"));
        this.reserveScript.setResultType(List.class);
    }

    public ReserveResponse reserve(UUID userId, UUID prodId, int qty) {
        List<String> keys = List.of(
                "Products:" + prodId,
                "reservation:" + userId + ":" + prodId
        );

        List<?> res = redis.execute(
                reserveScript,
                keys,
                String.valueOf(qty),
                String.valueOf(Instant.now().toEpochMilli()),
                "900"
        );

        if (res == null || res.isEmpty()) {
            return new ReserveResponse(ReserveStatus.ERROR, null);
        }

        int code = ((Number) res.get(0)).intValue();

        return switch (code) {
            case 1  -> new ReserveResponse(ReserveStatus.RESERVED,
                    UUID.fromString((String) res.get(1)));
            case -1 -> new ReserveResponse(ReserveStatus.PRODUCT_NOT_FOUND, null);
            case -2 -> new ReserveResponse(ReserveStatus.INSUFFICIENT_STOCK, null);
            case -3 -> new ReserveResponse(ReserveStatus.ALREADY_RESERVED, null);
            case -4 -> new ReserveResponse(ReserveStatus.INVALID_QUANTITY, null);
            case -5 -> new ReserveResponse(ReserveStatus.EXCEEDS_USER_LIMIT, null);
            case -6 -> new ReserveResponse(ReserveStatus.SALE_NOT_STARTED, null);
            case -7 -> new ReserveResponse(ReserveStatus.SALE_ENDED, null);
            default -> new ReserveResponse(ReserveStatus.ERROR, null);
        };
    }
}