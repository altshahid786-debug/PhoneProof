package com.phoneproof.core.model;

/**
 * Lifecycle state of an inspection session stored in Room.
 */
public enum InspectionStatus {
    CREATED("Created"),
    CONNECTING("Connecting"),
    AWAITING_AUTHORIZATION("Awaiting Authorization"),
    IN_PROGRESS("In Progress"),
    PAUSED_DISCONNECTED("Paused (USB Disconnected)"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    private final String displayLabel;

    InspectionStatus(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }

    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED;
    }
}
