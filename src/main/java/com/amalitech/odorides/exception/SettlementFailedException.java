package com.amalitech.odorides.exception;

public class SettlementFailedException extends Exception {
    public SettlementFailedException(String message) {
        super(message);
    }

    public SettlementFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
