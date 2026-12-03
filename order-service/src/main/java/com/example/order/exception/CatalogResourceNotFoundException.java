package com.example.order.exception;

public class CatalogResourceNotFoundException extends RuntimeException {
    public CatalogResourceNotFoundException(String message) {
        super(message);
    }
}