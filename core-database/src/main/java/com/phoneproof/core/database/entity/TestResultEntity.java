package com.phoneproof.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.phoneproof.core.model.TestCategory;
import com.phoneproof.core.model.TestMethod;
import com.phoneproof.core.model.TestStatus;

/**
 * Persisted result for a single diagnostic test inside an inspection session.
 */
@Entity(
        tableName = "test_results",
        foreignKeys = {
                @ForeignKey(
                        entity = InspectionEntity.class,
                        parentColumns = "id",
                        childColumns = "inspection_id",
                        onDelete = ForeignKey.CASCADE
                ),
                @ForeignKey(
                        entity = DiagnosticTestEntity.class,
                        parentColumns = "id",
                        childColumns = "test_id",
                        onDelete = ForeignKey.RESTRICT
                )
        },
        indices = {
                @Index(value = {"inspection_id", "test_id"}, unique = true),
                @Index("test_id"),
                @Index("status")
        }
)
public class TestResultEntity {
    @PrimaryKey
    @NonNull
    public String id;

    @NonNull
    @ColumnInfo(name = "inspection_id")
    public String inspectionId;

    @NonNull
    @ColumnInfo(name = "test_id")
    public String testId;

    @NonNull
    public TestCategory category;

    @NonNull
    @ColumnInfo(name = "test_name")
    public String testName;

    @NonNull
    public TestStatus status;

    @NonNull
    @ColumnInfo(name = "test_method")
    public TestMethod testMethod;

    @NonNull
    @ColumnInfo(name = "expected_value")
    public String expectedValue;

    @NonNull
    @ColumnInfo(name = "actual_value")
    public String actualValue;

    @NonNull
    @ColumnInfo(name = "technician_notes")
    public String technicianNotes;

    @NonNull
    @ColumnInfo(name = "error_info")
    public String errorInfo;

    @NonNull
    @ColumnInfo(name = "evidence_reference")
    public String evidenceReference;

    @ColumnInfo(name = "timestamp_ms")
    public long timestampMs;

    public TestResultEntity(
            @NonNull String id,
            @NonNull String inspectionId,
            @NonNull String testId,
            @NonNull TestCategory category,
            @NonNull String testName,
            @NonNull TestStatus status,
            @NonNull TestMethod testMethod,
            @NonNull String expectedValue,
            @NonNull String actualValue,
            @NonNull String technicianNotes,
            @NonNull String errorInfo,
            @NonNull String evidenceReference,
            long timestampMs
    ) {
        this.id = id;
        this.inspectionId = inspectionId;
        this.testId = testId;
        this.category = category;
        this.testName = testName;
        this.status = status;
        this.testMethod = testMethod;
        this.expectedValue = expectedValue;
        this.actualValue = actualValue;
        this.technicianNotes = technicianNotes;
        this.errorInfo = errorInfo;
        this.evidenceReference = evidenceReference;
        this.timestampMs = timestampMs;
    }
}
