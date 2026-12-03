package com.example.order.exception;

public class CatalogCircuitOpenException extends RuntimeException {
    public CatalogCircuitOpenException(String message, Throwable cause) {
        super(message, cause);
    }
}