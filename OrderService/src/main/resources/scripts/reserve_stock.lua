-- KEYS[1] = product:{prodId}                (hash)
-- KEYS[2] = reservation:{userId}:{prodId}   (string)
-- ARGV[1] = stockToReserve
-- ARGV[2] = nowMillis
-- ARGV[3] = reservation TTL (seconds)

local info = redis.call('HMGET', KEYS[1],
    'sellerId', 'availableStock', 'maxItemPerUser', 'startTime', 'endTime')

local sellerId = info[1]

-- 1) product exist nahi karta
if not sellerId then
    return {-1}
end

local stock   = tonumber(info[2])
local maxItem = tonumber(info[3])
local start   = tonumber(info[4])
local finish  = tonumber(info[5])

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

-- 4) already reserved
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

-- 7) sab theek: decrement + receipt
redis.call('HINCRBY', KEYS[1], 'availableStock', -want)
redis.call('SET', KEYS[2], want, 'EX', tonumber(ARGV[3]))

return {1, sellerId}