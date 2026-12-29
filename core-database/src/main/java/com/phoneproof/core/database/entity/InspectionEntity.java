package com.phoneproof.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.phoneproof.core.model.InspectionStatus;

/**
 * Root inspection session entity keyed strictly by UUID (never IMEI).
 */
@Entity(
        tableName = "inspections",
        foreignKeys = {
                @ForeignKey(
                        entity = DeviceEntity.class,
                        parentColumns = "id",
                        childColumns = "device_id",
                        onDelete = ForeignKey.SET_NULL
                ),
                @ForeignKey(
                        entity = CustomerEntity.class,
                        parentColumns = "id",
                        childColumns = "customer_id",
                        onDelete = ForeignKey.SET_NULL
                ),
                @ForeignKey(
                        entity = TechnicianEntity.class,
                        parentColumns = "id",
                        childColumns = "technician_id",
                        onDelete = ForeignKey.SET_NULL
                )
        },
        indices = {
                @Index("device_id"),
                @Index("customer_id"),
                @Index("technician_id"),
                @Index("status"),
                @Index("updated_at_ms")
        }
)
public class InspectionEntity {
    @PrimaryKey
    @NonNull
    public String id;

    @NonNull
    @ColumnInfo(name = "device_label")
    public String deviceLabel;

    @ColumnInfo(name = "device_id")
    public String deviceId;

    @ColumnInfo(name = "customer_id")
    public String customerId;

    @ColumnInfo(name = "technician_id")
    public String technicianId;

    @NonNull
    public InspectionStatus status;

    @ColumnInfo(name = "consent_granted")
    public boolean consentGranted;

    @ColumnInfo(name = "consent_timestamp_ms")
    public Long consentTimestampMs;

    @NonNull
    @ColumnInfo(name = "connection_summary")
    public String connectionSummary;

    @NonNull
    public String notes;

    @ColumnInfo(name = "created_at_ms")
    public long createdAtMs;

    @ColumnInfo(name = "updated_at_ms")
    public long updatedAtMs;

    @ColumnInfo(name = "completed_at_ms")
    public Long completedAtMs;

    public InspectionEntity(
            @NonNull String id,
            @NonNull String deviceLabel,
            String deviceId,
            String customerId,
            String technicianId,
            @NonNull InspectionStatus status,
            boolean consentGranted,
            Long consentTimestampMs,
            @NonNull String connectionSummary,
            @NonNull String notes,
            long createdAtMs,
            long updatedAtMs,
            Long completedAtMs
    ) {
        this.id = id;
        this.deviceLabel = deviceLabel;
        this.deviceId = deviceId;
        this.customerId = customerId;
        this.technicianId = technicianId;
        this.status = status;
        this.consentGranted = consentGranted;
        this.consentTimestampMs = consentTimestampMs;
        this.connectionSummary = connectionSummary;
        this.notes = notes;
        this.createdAtMs = createdAtMs;
        this.updatedAtMs = updatedAtMs;
        this.completedAtMs = completedAtMs;
    }
}
