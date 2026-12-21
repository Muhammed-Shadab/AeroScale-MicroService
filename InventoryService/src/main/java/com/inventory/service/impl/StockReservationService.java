package com.inventory.service.impl;

import com.inventory.entity.ReleaseResult;
import com.inventory.exception.ReciptNotFoundException;
import com.inventory.exception.RedisException;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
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
    private static final String RECEIPT_PREFIX = "reservation:";
    private static final String DEADLINE_ZSET  = "reservation:deadlines";
    private static final long CONFIRMED_TTL_SECONDS = 8640;


    private final StringRedisTemplate redis;
    private final DefaultRedisScript<Long> markOrderedScript;
    private final DefaultRedisScript<Long> releaseScript;
    private final DefaultRedisScript<Long> confirmScript;

    public StockReservationService(StringRedisTemplate redis) {
        this.redis = redis;
        this.markOrderedScript = load("scripts/mark_ordered.lua", Long.class);
        this.releaseScript     = load("scripts/release_stock.lua", Long.class);
        this.confirmScript     = load("scripts/confirm_order.lua", Long.class);
    }

    private static <T> DefaultRedisScript<T> load(String path, Class<T> resultType) {
        DefaultRedisScript<T> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource(path));
        script.setResultType(resultType);
        return script;
    }

    private static String member(UUID orderId) {
        return orderId.toString();
    }

    private static String receiptKey(UUID orderId) {
        return RECEIPT_PREFIX  + orderId;
    }



    // =====================================================================
    // 2) MARK ORDERED: receipt PENDING -> ORDERED (with orderId)
    //    true  = order bana sakte ho
    //    false = seat gayi (worker release kar chuka) -> order MAT banao
    // =====================================================================
    public boolean markOrdered( UUID orderId) throws ReciptNotFoundException{

        Long r = redis.execute(
                markOrderedScript,
                List.of(receiptKey(orderId))
        );
        if(r == null) throw new RedisException("There is Some Error while communicating with redis server");
        else if(r == 0) throw new ReciptNotFoundException("Receipt not found for order " + orderId);
        return true;
    }

    // =====================================================================
    // 3) RELEASE: do modes (ZSET worker vs DB reconciler / user cancel)
    // =====================================================================

    // ZSET WORKER ke liye: sirf PENDING (order bana hi nahi) ho tabhi release.
    public Integer releaseIfPending(UUID orderId) {
        return runRelease("PENDING_ONLY", orderId.toString());
    }

    // DB RECONCILER / USER CANCEL ke liye: DB order ko EXPIRED/CANCELLED kar chuka hai,
    public Integer releaseForOrder(UUID orderId) {
        return runRelease("FORCE", orderId.toString());
    }

    public int markConfirmed(UUID orderId) {
        Long r = redis.execute(
                confirmScript,
                List.of(receiptKey(orderId), DEADLINE_ZSET),
                member(orderId),
                String.valueOf(CONFIRMED_TTL_SECONDS)
        );
        if (r == null) throw new RedisException("Connection with redis failed");
        return r.intValue();
    }

    private Integer runRelease( String mode, String orderId) {
        Long r = redis.execute(
                releaseScript,
                List.of(PRODUCT_PREFIX , receiptKey(UUID.fromString(orderId)), DEADLINE_ZSET),
                member(UUID.fromString(orderId)), mode
        );


        if (r == null) throw new RedisException("Connection with redis failed");
        return r.intValue();
//        return switch (r.intValue()) {
//            case -1  -> ReleaseResult.RELEASED;
//            case 2  -> ReleaseResult.KEPT_ORDERED;
//            default -> ReleaseResult.ALREADY_GONE;   // receipt nahi thi ya kisi aur order ki thi
//        };
    }

    // =====================================================================
    // 4) Worker ke liye helpers
    // =====================================================================

    // ZSET se wo members jinka deadline (score) <= abhi. Ek baar mein max `limit` (batch).
    public Set<String> findExpiredMembers(int limit) {
        return redis.opsForZSet()
                .rangeByScore(DEADLINE_ZSET, 0, Instant.now().toEpochMilli(), 0, limit);
    }


    // Kharab/unparseable member ko ZSET se hatao, warna worker har second usi pe atkega
    public void dropMember(String member) {
        redis.opsForZSet().remove(DEADLINE_ZSET, member);
    }
}