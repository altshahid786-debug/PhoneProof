package com.phoneproof.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Security and operational audit trail. Must never store sensitive customer PII or secrets.
 */
@Entity(
        tableName = "audit_events",
        indices = {
                @Index("inspection_id"),
                @Index("timestamp_ms")
        }
)
public class AuditEventEntity {
    @PrimaryKey
    @NonNull
    public String id;

    @ColumnInfo(name = "inspection_id")
    public String inspectionId;

    @NonNull
    @ColumnInfo(name = "event_type")
    public String eventType;

    @NonNull
    public String summary;

    @ColumnInfo(name = "timestamp_ms")
    public long timestampMs;

    public AuditEventEntity(
            @NonNull String id,
            String inspectionId,
            @NonNull String eventType,
            @NonNull String summary,
            long timestampMs
    ) {
        this.id = id;
        this.inspectionId = inspectionId;
        this.eventType = eventType;
        this.summary = summary;
        this.timestampMs = timestampMs;
    }
}
