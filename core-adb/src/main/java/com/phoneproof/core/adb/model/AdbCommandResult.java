package com.phoneproof.core.adb.model;

import com.phoneproof.core.model.AdbCommandAllowlist;

/**
 * Result of executing one strictly allowlisted read-only ADB operation.
 */
public final class AdbCommandResult {
    private final AdbCommandAllowlist.Operation operation;
    private final String output;
    private final boolean truncated;
    private final long durationMs;
    private final String errorMessage;

    public AdbCommandResult(
            AdbCommandAllowlist.Operation operation,
            String output,
            boolean truncated,
            long durationMs,
            String errorMessage
    ) {
        this.operation = operation;
        this.output = output == null ? "" : output;
        this.truncated = truncated;
        this.durationMs = durationMs;
        this.errorMessage = errorMessage == null ? "" : errorMessage;
    }

    public AdbCommandAllowlist.Operation getOperation() {
        return operation;
    }

    public String getOutput() {
        return output;
    }

    public boolean isTruncated() {
        return truncated;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public boolean isSuccess() {
        return errorMessage.isEmpty();
    }
}
