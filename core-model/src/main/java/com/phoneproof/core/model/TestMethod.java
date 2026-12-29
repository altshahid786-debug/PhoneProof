package com.phoneproof.core.model;

/**
 * Honest indicator of how a diagnostic measurement or observation was obtained.
 */
public enum TestMethod {
    USB_DESCRIPTOR("USB Descriptor"),
    AUTOMATED_ADB("ADB Read-Only"),
    GUIDED_MANUAL("Guided Manual"),
    VISUAL_REFERENCE("Visual Reference (Controller)"),
    UNAVAILABLE("Unavailable");

    private final String displayLabel;

    TestMethod(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }
}
