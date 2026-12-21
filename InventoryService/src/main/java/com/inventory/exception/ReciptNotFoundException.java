package com.inventory.exception;

public class ReciptNotFoundException extends RuntimeException{

    public ReciptNotFoundException(String msg) {
        super(msg);
    }
}
