package com.phoneproof.core.model;

import java.util.Objects;

/**
 * Common immutable diagnostic result structure used across automated and guided tests.
 */
public final class DiagnosticResult {
    private final String testId;
    private final TestCategory category;
    private final String testName;
    private final TestStatus status;
    private final long timestampEpochMs;
    private final TestMethod testMethod;
    private final String expectedValue;
    private final String actualValue;
    private final String technicianNotes;
    private final String errorInfo;
    private final String evidenceReference;

    public DiagnosticResult(
            String testId,
            TestCategory category,
            String testName,
            TestStatus status,
            long timestampEpochMs,
            TestMethod testMethod,
            String expectedValue,
            String actualValue,
            String technicianNotes,
            String errorInfo,
            String evidenceReference
    ) {
        this.testId = requireNonBlank(testId, "testId");
        this.category = Objects.requireNonNull(category, "category");
        this.testName = requireNonBlank(testName, "testName");
        this.status = Objects.requireNonNull(status, "status");
        this.timestampEpochMs = timestampEpochMs;
        this.testMethod = Objects.requireNonNull(testMethod, "testMethod");
        this.expectedValue = nonNull(expectedValue);
        this.actualValue = nonNull(actualValue);
        this.technicianNotes = nonNull(technicianNotes);
        this.errorInfo = nonNull(errorInfo);
        this.evidenceReference = nonNull(evidenceReference);
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value.trim();
    }

    private static String nonNull(String value) {
        return value == null ? "" : value;
    }

    public String getTestId() {
        return testId;
    }

    public TestCategory getCategory() {
        return category;
    }

    public String getTestName() {
        return testName;
    }

    public TestStatus getStatus() {
        return status;
    }

    public long getTimestampEpochMs() {
        return timestampEpochMs;
    }

    public TestMethod getTestMethod() {
        return testMethod;
    }

    public String getExpectedValue() {
        return expectedValue;
    }

    public String getActualValue() {
        return actualValue;
    }

    public String getTechnicianNotes() {
        return technicianNotes;
    }

    public String getErrorInfo() {
        return errorInfo;
    }

    public String getEvidenceReference() {
        return evidenceReference;
    }
}
