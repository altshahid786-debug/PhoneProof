package com.phoneproof.core.model;

/**
 * Common status values for every diagnostic test result in PhoneProof.
 * Unperformed tests must remain NOT_TESTED and unsupported ones UNAVAILABLE.
 */
public enum TestStatus {
    PASS("Pass"),
    FAIL("Fail"),
    WARNING("Warning"),
    NOT_TESTED("Not Tested"),
    UNAVAILABLE("Unavailable");

    private final String displayLabel;

    TestStatus(String displayLabel) {
        this.displayLabel = displayLabel;
    }

    public String getDisplayLabel() {
        return displayLabel;
    }
}
