package com.phoneproof.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Local evidence attachment (e.g., inspection photo) linked to an inspection session.
 */
@Entity(
        tableName = "attachments",
        foreignKeys = {
                @ForeignKey(
                        entity = InspectionEntity.class,
                        parentColumns = "id",
                        childColumns = "inspection_id",
                        onDelete = ForeignKey.CASCADE
                )
        },
        indices = {
                @Index("inspection_id")
        }
)
public class AttachmentEntity {
    @PrimaryKey
    @NonNull
    public String id;

    @NonNull
    @ColumnInfo(name = "inspection_id")
    public String inspectionId;

    @ColumnInfo(name = "test_result_id")
    public String testResultId;

    @NonNull
    @ColumnInfo(name = "mime_type")
    public String mimeType;

    @NonNull
    @ColumnInfo(name = "local_uri")
    public String localUri;

    @NonNull
    public String caption;

    @ColumnInfo(name = "created_at_ms")
    public long createdAtMs;

    public AttachmentEntity(
            @NonNull String id,
            @NonNull String inspectionId,
            String testResultId,
            @NonNull String mimeType,
            @NonNull String localUri,
            @NonNull String caption,
            long createdAtMs
    ) {
        this.id = id;
        this.inspectionId = inspectionId;
        this.testResultId = testResultId;
        this.mimeType = mimeType;
        this.localUri = localUri;
        this.caption = caption;
        this.createdAtMs = createdAtMs;
    }
}
