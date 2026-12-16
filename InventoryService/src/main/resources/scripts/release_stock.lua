-- ============================================================
-- release_stock.lua : stock wapas karo (mode-based: PENDING_ONLY ya FORCE)
-- ============================================================
-- KEYS[1] = Products:{prodId}             (HASH, availableStock yahin hai)
-- KEYS[2] = reservation:{orderId}   (HASH, receipt)
-- KEYS[3] = reservation:deadlines           (ZSET)
--
-- ARGV[1] = zsetMember      ("{orderId}")
-- ARGV[2] = mode            ("PENDING_ONLY" -> ZSET worker | "FORCE" -> DB reconciler / user cancel)
--
-- Return:
--   1 = stock wapas + receipt delete + ZSET se hata diya (RELEASED)
--   2 = ORDERED hai aur mode PENDING_ONLY tha -> stock ko haath nahi lagaya, sirf ZSET saaf (KEPT_ORDERED)
--   0 = receipt nahi thi ya FORCE mein orderId match nahi hua (ALREADY_GONE)

local data = redis.call('HMGET', KEYS[2], 'status', 'qty','productId')
local st = data[1]
local qty = tonumber(data[2])
local productId = data[3]

local member = ARGV[1]
local mode = ARGV[2]



-- Receipt exist nahi karti (pehle hi release ho chuki / duplicate call)
if not st then
    if mode == 'PENDING_ONLY' then
        redis.call('ZREM', KEYS[3], member)
    end
    return 0
end
local newKey = KEYS[1] .. productId
-- 1) ZSET Expiry Worker: sirf tab release jab abhi bhi PENDING ho
if mode == 'PENDING_ONLY' then
    if st == 'PENDING' then
        redis.call('HINCRBY', newKey, 'availableStock', qty)
        redis.call('DEL', KEYS[2])
        redis.call('ZREM', KEYS[3], member)
        return -1
    end
    -- ORDERED ho chuka hai -> stock ko haath mat lagao, sirf ZSET se hatao
    redis.call('ZREM', KEYS[3], member)
    return qty
end

-- 2) DB Reconciler / User Cancel: ORDERED se bhi release hoga,
--    par tabhi jab receipt ISI orderId ki ho (rebuy ke baad purane order ka late release safe rahega)
if mode == 'FORCE' then
    redis.call('HINCRBY', newKey, 'availableStock', qty)
    redis.call('DEL', KEYS[2])
    redis.call('ZREM', KEYS[3], member)
    return -1
end

return 0