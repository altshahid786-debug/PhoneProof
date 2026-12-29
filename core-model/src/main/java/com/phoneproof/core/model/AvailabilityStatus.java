package com.phoneproof.core.model;

/**
 * Availability state for every collected device property.
 */
public enum AvailabilityStatus {
    AVAILABLE("Available"),
    RESTRICTED("Restricted"),
    UNAVAILABLE("Unavailable"),
    NOT_COLLECTED("Not Collected");

    private final String displayLabel;

    AvailabilityStatus(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }
}
