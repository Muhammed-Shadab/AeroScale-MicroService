package com.inventory.entity;

// release_stock.lua ke return code (1/2/0) ka Java naam
public enum ReleaseResult {
    RELEASED,       // stock wapas aaya + receipt delete
    KEPT_ORDERED,   // ORDERED tha -> ZSET worker ne haath nahi lagaya
    ALREADY_GONE    // receipt pehle hi nahi thi ya kisi aur orderId ki thi
}