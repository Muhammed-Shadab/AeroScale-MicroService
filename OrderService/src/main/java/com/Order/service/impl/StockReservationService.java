package com.Order.service.impl;

import com.Order.entity.ReleaseResult;
import com.Order.entity.ReserveResponse;
import com.Order.entity.ReserveStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Sirf Redis se baat karta hai. Yaha koi business decision nahi hota
 * ("kab reserve karna hai", "kab order banana hai" -> ye OrderServiceImpl ka kaam hai).
 */
@Service
public class StockReservationService {

    // ---- Redis keys (ProductService "Products:{id}" hi likhta hai, wahi naam rakha) ----
    private static final String PRODUCT_PREFIX = "Products:";
    private static final String RECEIPT_PREFIX = "reservation:";          // reservation:{userId}:{prodId}
    private static final String DEADLINE_ZSET  = "reservation:deadlines"; // member={userId}:{prodId}

    // ZSET deadline: order banne ke liye itna time (60-90s). Isse zyada laga -> seat wapas.
    @Value("${reservation.order-window-seconds:90}")
    private long orderWindowSeconds;

    // Receipt ka safety TTL. PAYMENT window se bada rakho (ORDERED receipt payment tak zinda chahiye)
    @Value("${reservation.receipt-ttl-seconds:7200}")
    private long receiptTtlSeconds;

    private final StringRedisTemplate redis;
    private final DefaultRedisScript<List> reserveScript;
    private final DefaultRedisScript<Long> markOrderedScript;
    private final DefaultRedisScript<Long> releaseScript;

    public StockReservationService(StringRedisTemplate redis) {
        this.redis = redis;
        this.reserveScript     = load("scripts/reserve_stock.lua", List.class);
        this.markOrderedScript = load("scripts/mark_ordered.lua", Long.class);
        this.releaseScript     = load("scripts/release_stock.lua", Long.class);
    }

    private static <T> DefaultRedisScript<T> load(String path, Class<T> resultType) {
        DefaultRedisScript<T> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource(path));
        script.setResultType(resultType);
        return script;
    }

    private static String member(UUID orderId) {
        return orderId.toString();   // UUID mein ':' nahi hota, to baad mein safely split ho jayega
    }

    private static String receiptKey(UUID orderId) {
        return RECEIPT_PREFIX  + orderId;
    }

    // =====================================================================
    // 1) RESERVE: seat lo (stock ghatao + PENDING receipt + deadline ZSET entry)
    // =====================================================================
    public ReserveResponse reserve(UUID userId, UUID prodId, int qty,UUID orderId) {
        long now       = Instant.now().toEpochMilli();
        long zSetDeadLine  = now + orderWindowSeconds * 1000L;
        long reciptDeadline = receiptTtlSeconds;

        List<String> keys = List.of(
                PRODUCT_PREFIX + prodId,
                receiptKey(orderId),
                DEADLINE_ZSET
        );

        List<?> res = redis.execute(
                reserveScript,
                keys,
                String.valueOf(qty),
                String.valueOf(now),
                String.valueOf(zSetDeadLine),
                String.valueOf(reciptDeadline),
                member(orderId),
                String.valueOf(prodId)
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


    // Kharab/unparseable member ko ZSET se hatao, warna worker har second usi pe atkega
    public void dropMember(String member) {
        redis.opsForZSet().remove(DEADLINE_ZSET, member);
    }
}