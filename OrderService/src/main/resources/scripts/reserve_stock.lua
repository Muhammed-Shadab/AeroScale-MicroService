-- ============================================================
-- reserve_stock.lua  :  "seat" lene ki atomic koshish
-- ============================================================
-- KEYS[1] = Products:{prodId}               (HASH)  -> product ka live stock + sale window
-- KEYS[2] = reservation:{orderId}  (HASH)  -> RECEIPT (ab string nahi, hash hai)
-- KEYS[3] = reservation:deadlines          (ZSET)  -> member = "{orderId}", score = deadlineMs
--
-- ARGV[1] = stockToReserve
-- ARGV[2] = nowMillis
-- ARGV[3] = deadlineMillis  (ORDER BANNE ka last time = now + 60..90s. Payment window nahi!)
-- ARGV[4] = receiptTtlSec   (safety net; payment window se LAMBA hona chahiye, nahi to ORDERED receipt beech mein mar jayegi)
-- ARGV[5] = zsetMember {orderId}
-- ARGV[6] = productId

local info = redis.call('HMGET', KEYS[1],
    'sellerId', 'availableStock', 'maxItemPerUser', 'startTime', 'endTime','price')

local sellerId = info[1]

-- 1) product exist nahi karta
if not sellerId then
    return {-1}
end

local stock   = tonumber(info[2])
local maxItem = tonumber(info[3])
local start   = tonumber(info[4])
local finish  = tonumber(info[5])
local price = tonumber(info[6])

local want = tonumber(ARGV[1])
local now  = tonumber(ARGV[2])

-- 2) invalid quantity
if not want or want <= 0 or want ~= math.floor(want) then
    return {-4}
end

-- 3) sale time window
if now < start then
    return {-6}   -- sale abhi start nahi hui
end
if now > finish then
    return {-7}   -- sale khatam
end

-- 4) already reserved (receipt hash exist karta hai = is user ke paas seat hai)
if redis.call('EXISTS', KEYS[2]) == 1 then
    return {-3}
end

-- 5) per user limit
if want > maxItem then
    return {-5}
end

-- 6) stock kam hai
if stock < want then
    return {-2}
end

-- 7) sab theek: stock ghatao + receipt banao + deadline ZSET mein daalo (SAB EK ATOMIC STEP MEIN)
redis.call('HINCRBY', KEYS[1], 'availableStock', -want)

-- receipt: status PENDING = "seat mili hai, order abhi bana nahi"
redis.call('HSET', KEYS[2],
    'qty',       want,
    'status',    'PENDING',
    'createdAt', now,
    'deadline',  ARGV[3],
    'productId', ARGV[6])
redis.call('EXPIRE', KEYS[2], tonumber(ARGV[4]))

-- deadline ZSET: expiry worker isi se pata karta hai "kiska order-banne ka time khatam hua"
redis.call('ZADD', KEYS[3], ARGV[3], ARGV[5])

return {1, sellerId, tostring(price)}