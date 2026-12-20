package com.Order.exception;

import com.Order.entity.ReserveStatus;

public class RedisException extends RuntimeException{

    // Reserve ka result kya tha (INSUFFICIENT_STOCK, SALE_ENDED, ...). null ho sakta hai.
    private final ReserveStatus status;

    public RedisException(String msg) {
        super(msg);
        this.status = null;
    }

    public RedisException(String msg, ReserveStatus status) {
        super(msg);
        this.status = status;
    }

    public RedisException(String msg, ReserveStatus status, Throwable cause) {
        super(msg, cause);
        this.status = status;
    }

    public ReserveStatus getStatus() {
        return status;
    }
}
