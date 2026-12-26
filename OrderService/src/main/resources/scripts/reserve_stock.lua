-- KEYS[1]=Products:{prodId}  KEYS[2]=reservation:{orderId}  KEYS[3]=reservation:deadlines
-- KEYS[4]=idem:{buyerId}:{idempotencyKey}   KEYS[5]=userqty:{prodId}:{buyerId}
-- ARGV: 1=qty 2=nowMs 3=deadlineMs 4=receiptTtlSec 5=orderId 6=productId

-- 1) duplicate request? (sabse pehle, taaki retry pe "out of stock" na mile)
local existing = redis.call('GET', KEYS[4])
if existing then
    return {-8, existing}
end
local info = redis.call('HMGET', KEYS[1],
    'sellerId', 'availableStock', 'maxItemPerUser', 'startTime', 'endTime', 'price')
local sellerId = info[1]
if not sellerId then return {-1} end

local stock   = tonumber(info[2])
local maxItem = tonumber(info[3])
local start   = tonumber(info[4])
local finish  = tonumber(info[5])
local price   = tonumber(info[6])
local want    = tonumber(ARGV[1])
local now     = tonumber(ARGV[2])

if not want or want <= 0 or want ~= math.floor(want) then return {-4} end
if now < start then return {-6} end
if now > finish then return {-7} end
if redis.call('EXISTS', KEYS[2]) == 1 then return {-3} end

-- 2) per user limit: is buyer ke SAARE orders milake
local has = tonumber(redis.call('GET', KEYS[5]) or '0')
if has + want > maxItem then return {-5} end

if stock < want then return {-2} end

-- 3) sab ek atomic step me
redis.call('HINCRBY', KEYS[1], 'availableStock', -want)

redis.call('INCRBY', KEYS[5], want)
redis.call('PEXPIREAT', KEYS[5], finish + 3600000)

redis.call('SET', KEYS[4], ARGV[5], 'EX', 86400)

redis.call('HSET', KEYS[2],
    'qty', want, 'status', 'PENDING', 'createdAt', now, 'deadline', ARGV[3],
    'productId', ARGV[6], 'userKey', KEYS[5], 'idemKey', KEYS[4])
redis.call('EXPIRE', KEYS[2], tonumber(ARGV[4]))
redis.call('ZADD', KEYS[3], ARGV[3], ARGV[5])

return {1, sellerId, tostring(price)}
