-- KEYS[1]="Products:" prefix  KEYS[2]=reservation:{orderId}  KEYS[3]=reservation:deadlines
-- ARGV[1]=orderId  ARGV[2]=mode: PENDING_ONLY (expiry worker) | FORCE (cancel) | ROLLBACK (DB save fail)

local data = redis.call('HMGET', KEYS[2], 'status', 'qty', 'productId', 'userKey', 'idemKey')
local st, qty, productId = data[1], tonumber(data[2]), data[3]
local userKey, idemKey = data[4], data[5]
local member, mode = ARGV[1], ARGV[2]

if not st then
    if mode == 'PENDING_ONLY' then redis.call('ZREM', KEYS[3], member) end
    return 0
end

-- ORDERED receipt ko expiry worker haath nahi lagata
if mode == 'PENDING_ONLY' and st ~= 'PENDING' then
    redis.call('ZREM', KEYS[3], member)
    return qty
end

redis.call('HINCRBY', KEYS[1] .. productId, 'availableStock', qty)

-- buyer ka quota wapas
if userKey and redis.call('EXISTS', userKey) == 1 then
    if redis.call('DECRBY', userKey, qty) <= 0 then redis.call('DEL', userKey) end
end

-- order DB me bana hi nahi → same key se retry allow karo. Cancel (FORCE) me key rehti hai.
if idemKey and mode ~= 'FORCE' then
    redis.call('DEL', idemKey)
end

redis.call('DEL', KEYS[2])
redis.call('ZREM', KEYS[3], member)
return -1
