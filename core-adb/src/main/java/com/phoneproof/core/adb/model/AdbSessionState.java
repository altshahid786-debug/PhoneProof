package com.phoneproof.core.adb.model;

/**
 * Lifecycle state of the PhoneProof ADB Host session.
 */
public enum AdbSessionState {
    DISCONNECTED("ADB Disconnected"),
    CONNECTING("Negotiating ADB Handshake"),
    AUTH_SIGNING("Authenticating Key"),
    AWAITING_OWNER_APPROVAL("Awaiting Owner Approval on Target"),
    AUTHORIZED("ADB Authorized (Read-Only)"),
    READING_TELEMETRY("Reading Allowlisted Telemetry"),
    AUTH_REJECTED("ADB Authorization Rejected"),
    TIMEOUT("ADB Timed Out"),
    ERROR("ADB Error");

    private final String displayLabel;

    AdbSessionState(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }
}
