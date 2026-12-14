-- ============================================================
-- mark_ordered.lua : receipt PENDING -> ORDERED (compare-and-set + orderId bind)
-- ============================================================
-- KEYS[1] = reservation:{userId}:{prodId}   (HASH, receipt)
-- ARGV[1] = orderId
--
-- Return:
--   1 = PENDING tha, ab ORDERED + orderId save ho gaya (order bana sakte ho)
--   2 = pehle se ISI orderId ke liye ORDERED tha (duplicate call, idempotent -> OK)
--   0 = receipt nahi hai (expired/released) YA kisi aur orderId ki hai -> order MAT banao

local data = redis.call('HMGET', KEYS[1], 'status', 'orderId')
local st = data[1]
local existingOrderId = data[2]
local orderId = ARGV[1]

if not st then
    return 0
end

if st == 'PENDING' then
    redis.call('HSET', KEYS[1], 'status', 'ORDERED', 'orderId', orderId)
    return 1
end

if st == 'ORDERED' then
    if existingOrderId == orderId then
        return 2
    end
    return 0
end

return 0