package com.phoneproof.core.database;

import androidx.room.TypeConverter;

import com.phoneproof.core.model.AvailabilityStatus;
import com.phoneproof.core.model.InspectionStatus;
import com.phoneproof.core.model.TestCategory;
import com.phoneproof.core.model.TestMethod;
import com.phoneproof.core.model.TestStatus;

/**
 * Room TypeConverters mapping PhoneProof enums cleanly to durable string names.
 */
public final class Converters {

    @TypeConverter
    public static String fromInspectionStatus(InspectionStatus value) {
        return value == null ? null : value.name();
    }

    @TypeConverter
    public static InspectionStatus toInspectionStatus(String value) {
        if (value == null) {
            return InspectionStatus.CREATED;
        }
        try {
            return InspectionStatus.valueOf(value);
        } catch (IllegalArgumentException ex) {
            return InspectionStatus.CREATED;
        }
    }

    @TypeConverter
    public static String fromTestStatus(TestStatus value) {
        return value == null ? null : value.name();
    }

    @TypeConverter
    public static TestStatus toTestStatus(String value) {
        if (value == null) {
            return TestStatus.NOT_TESTED;
        }
        try {
            return TestStatus.valueOf(value);
        } catch (IllegalArgumentException ex) {
            return TestStatus.NOT_TESTED;
        }
    }

    @TypeConverter
    public static String fromTestCategory(TestCategory value) {
        return value == null ? null : value.name();
    }

    @TypeConverter
    public static TestCategory toTestCategory(String value) {
        if (value == null) {
            return TestCategory.DEVICE;
        }
        try {
            return TestCategory.valueOf(value);
        } catch (IllegalArgumentException ex) {
            return TestCategory.DEVICE;
        }
    }

    @TypeConverter
    public static String fromTestMethod(TestMethod value) {
        return value == null ? null : value.name();
    }

    @TypeConverter
    public static TestMethod toTestMethod(String value) {
        if (value == null) {
            return TestMethod.UNAVAILABLE;
        }
        try {
            return TestMethod.valueOf(value);
        } catch (IllegalArgumentException ex) {
            return TestMethod.UNAVAILABLE;
        }
    }

    @TypeConverter
    public static String fromAvailabilityStatus(AvailabilityStatus value) {
        return value == null ? null : value.name();
    }

    @TypeConverter
    public static AvailabilityStatus toAvailabilityStatus(String value) {
        if (value == null) {
            return AvailabilityStatus.NOT_COLLECTED;
        }
        try {
            return AvailabilityStatus.valueOf(value);
        } catch (IllegalArgumentException ex) {
            return AvailabilityStatus.NOT_COLLECTED;
        }
    }
}
