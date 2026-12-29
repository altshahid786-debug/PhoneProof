package com.phoneproof.core.usb;

import java.util.Locale;

/**
 * Immutable result of reading device info and storage over standard USB MTP (File Transfer mode).
 * Works with ZERO Developer Options, ZERO USB Debugging, and ZERO app installed on the target phone.
 */
public final class MtpProbeResult {
    private final boolean success;
    private final String manufacturer;
    private final String model;
    private final String version;
    private final long totalBytes;
    private final long freeBytes;
    private final String storageSummary;
    private final String errorMessage;
    private final long collectedAtMs;

    public MtpProbeResult(
            boolean success,
            String manufacturer,
            String model,
            String version,
            long totalBytes,
            long freeBytes,
            String storageSummary,
            String errorMessage,
            long collectedAtMs
    ) {
        this.success = success;
        this.manufacturer = nonNull(manufacturer);
        this.model = nonNull(model);
        this.version = nonNull(version);
        this.totalBytes = Math.max(0L, totalBytes);
        this.freeBytes = Math.max(0L, freeBytes);
        this.storageSummary = nonNull(storageSummary);
        this.errorMessage = nonNull(errorMessage);
        this.collectedAtMs = collectedAtMs;
    }

    public static MtpProbeResult failure(String errorMessage, long nowMs) {
        return new MtpProbeResult(false, "", "", "", 0L, 0L, "", errorMessage, nowMs);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public String getModel() {
        return model;
    }

    public String getVersion() {
        return version;
    }

    public long getTotalBytes() {
        return totalBytes;
    }

    public long getFreeBytes() {
        return freeBytes;
    }

    public String getStorageSummary() {
        return storageSummary;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public long getCollectedAtMs() {
        return collectedAtMs;
    }

    public String getDeviceDisplayName() {
        String combined = (manufacturer + " " + model).trim();
        return combined.isEmpty() ? "Unknown MTP Device" : combined;
    }

    public String toCompactSummary() {
        if (!success) {
            return "MTP unavailable: " + (errorMessage.isEmpty() ? "no data returned" : errorMessage);
        }
        StringBuilder sb = new StringBuilder(getDeviceDisplayName());
        if (!version.isEmpty()) {
            sb.append(" (ver ").append(version).append(')');
        }
        if (!storageSummary.isEmpty()) {
            sb.append(" • ").append(storageSummary);
        }
        return sb.toString();
    }

    public static String formatGiB(long bytes) {
        double gib = bytes / 1073741824.0;
        return String.format(Locale.US, "%.1f GiB", gib);
    }

    private static String nonNull(String s) {
        return s == null ? "" : s.trim();
    }
}
