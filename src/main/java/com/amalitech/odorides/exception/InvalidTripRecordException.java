package com.amalitech.odorides.exception;

public class InvalidTripRecordException extends Exception {
    public InvalidTripRecordException(String message) {
        super(message);
    }

    public InvalidTripRecordException(String message, Throwable cause) {
        super(message, cause);
    }
}
