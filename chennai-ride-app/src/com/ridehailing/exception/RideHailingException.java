package com.ridehailing.exception;

/**
 * Base checked exception for expected business failures in the ride-hailing engine.
 */
public class RideHailingException extends Exception {
    public RideHailingException(String message) {
        super(message);
    }

    public RideHailingException(String message, Throwable cause) {
        super(message, cause);
    }
}
