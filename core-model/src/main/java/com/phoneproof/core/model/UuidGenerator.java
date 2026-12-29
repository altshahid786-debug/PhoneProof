package com.phoneproof.core.model;

import java.util.UUID;

/**
 * Generates UUID v4 identifiers for inspections, devices, customers, and reports.
 * Hardware identifiers such as IMEI must never be used as database primary keys.
 */
public final class UuidGenerator {
    private UuidGenerator() {
    }

    public static String newId() {
        return UUID.randomUUID().toString();
    }
}
