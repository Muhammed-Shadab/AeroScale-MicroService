package com.inventory.exception;

public class OrderGotCancelled extends RuntimeException{

    public OrderGotCancelled(String msg) {
        super(msg);
    }
}
