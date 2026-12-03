package com.example.catalog.batch;

public class CsvRowValidationException extends RuntimeException {
    private final long lineNumber;

    public CsvRowValidationException(long lineNumber, String message) {
        super(message);
        this.lineNumber = lineNumber;
    }

    public long getLineNumber() {
        return lineNumber;
    }
}