-- ============================================================
-- confirm_order.lua : receipt ORDERED -> CONFIRMED (payment done)
-- ============================================================
-- KEYS[1] = reservation:{orderId}      (HASH, receipt)
-- KEYS[2] = reservation:deadlines      (ZSET)
--
-- ARGV[1] = zsetMember  ("{orderId}")
-- ARGV[2] = confirmedTtlSec  (e.g. 86400, receipt kept briefly for idempotency)
--
-- Return:
--   1 = ORDERED tha, ab CONFIRMED
--   2 = pehle se CONFIRMED (duplicate call, idempotent -> OK)
--   0 = receipt nahi hai (TTL/Redis flush) -> sirf log karo, reconcile baad mein
--  -1 = receipt PENDING hai (order-intent process hi nahi hua, ye nahi hona chahiye)

local st = redis.call('HGET', KEYS[1], 'status')

if not st then
    redis.call('ZREM', KEYS[2], ARGV[1])
    return 0
end

if st == 'CONFIRMED' then
    redis.call('ZREM', KEYS[2], ARGV[1])
    return 2
end

if st == 'ORDERED' then
    redis.call('HSET', KEYS[1], 'status', 'CONFIRMED')
    redis.call('EXPIRE', KEYS[1], tonumber(ARGV[2]))   -- 15min TTL ko 24hr se replace
    redis.call('ZREM', KEYS[2], ARGV[1])               -- deadline worker ko ab isse kaam nahi
    return 1
end

return -1