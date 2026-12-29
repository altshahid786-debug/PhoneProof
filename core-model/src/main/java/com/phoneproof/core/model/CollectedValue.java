package com.phoneproof.core.model;

import java.util.Objects;

/**
 * Wraps a collected device attribute with provenance, availability, timestamp, and limitations.
 * Never fabricates missing values.
 */
public final class CollectedValue<T> {
    private final T value;
    private final TestMethod collectionMethod;
    private final AvailabilityStatus availabilityStatus;
    private final long collectedAtEpochMs;
    private final String limitations;

    public CollectedValue(
            T value,
            TestMethod collectionMethod,
            AvailabilityStatus availabilityStatus,
            long collectedAtEpochMs,
            String limitations
    ) {
        this.value = value;
        this.collectionMethod = Objects.requireNonNull(collectionMethod, "collectionMethod");
        this.availabilityStatus = Objects.requireNonNull(availabilityStatus, "availabilityStatus");
        this.collectedAtEpochMs = collectedAtEpochMs;
        this.limitations = limitations == null ? "" : limitations;
    }

    public static <T> CollectedValue<T> available(T value, TestMethod method, long timestampMs) {
        return new CollectedValue<>(value, method, AvailabilityStatus.AVAILABLE, timestampMs, "");
    }

    public static <T> CollectedValue<T> unavailable(String reason, long timestampMs) {
        return new CollectedValue<>(null, TestMethod.UNAVAILABLE, AvailabilityStatus.UNAVAILABLE, timestampMs, reason);
    }

    public static <T> CollectedValue<T> restricted(String reason, long timestampMs) {
        return new CollectedValue<>(null, TestMethod.UNAVAILABLE, AvailabilityStatus.RESTRICTED, timestampMs, reason);
    }

    public static <T> CollectedValue<T> notCollected(String reason, long timestampMs) {
        return new CollectedValue<>(null, TestMethod.UNAVAILABLE, AvailabilityStatus.NOT_COLLECTED, timestampMs, reason);
    }

    public T getValue() {
        return value;
    }

    public TestMethod getCollectionMethod() {
        return collectionMethod;
    }

    public AvailabilityStatus getAvailabilityStatus() {
        return availabilityStatus;
    }

    public long getCollectedAtEpochMs() {
        return collectedAtEpochMs;
    }

    public String getLimitations() {
        return limitations;
    }

    public boolean isAvailable() {
        return availabilityStatus == AvailabilityStatus.AVAILABLE && value != null;
    }
}
