package com.phoneproof.core.adb.model;

/**
 * Typed exception for ADB handshake, authorization, timeout, and transport errors.
 */
public class AdbException extends Exception {
    private final AdbSessionState stateHint;

    public AdbException(AdbSessionState stateHint, String message) {
        super(message);
        this.stateHint = stateHint;
    }

    public AdbException(AdbSessionState stateHint, String message, Throwable cause) {
        super(message, cause);
        this.stateHint = stateHint;
    }

    public AdbSessionState getStateHint() {
        return stateHint;
    }
}
