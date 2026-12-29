package com.phoneproof.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Metadata for generated PDF inspection reports (generation scheduled for Phase 7).
 */
@Entity(
        tableName = "reports",
        foreignKeys = {
                @ForeignKey(
                        entity = InspectionEntity.class,
                        parentColumns = "id",
                        childColumns = "inspection_id",
                        onDelete = ForeignKey.CASCADE
                )
        },
        indices = {
                @Index("inspection_id"),
                @Index(value = "verification_id", unique = true)
        }
)
public class ReportEntity {
    @PrimaryKey
    @NonNull
    public String id;

    @NonNull
    @ColumnInfo(name = "inspection_id")
    public String inspectionId;

    @NonNull
    @ColumnInfo(name = "verification_id")
    public String verificationId;

    @NonNull
    @ColumnInfo(name = "file_path")
    public String filePath;

    @NonNull
    @ColumnInfo(name = "sha256_hash")
    public String sha256Hash;

    @ColumnInfo(name = "signed_locally")
    public boolean signedLocally;

    @ColumnInfo(name = "created_at_ms")
    public long createdAtMs;

    public ReportEntity(
            @NonNull String id,
            @NonNull String inspectionId,
            @NonNull String verificationId,
            @NonNull String filePath,
            @NonNull String sha256Hash,
            boolean signedLocally,
            long createdAtMs
    ) {
        this.id = id;
        this.inspectionId = inspectionId;
        this.verificationId = verificationId;
        this.filePath = filePath;
        this.sha256Hash = sha256Hash;
        this.signedLocally = signedLocally;
        this.createdAtMs = createdAtMs;
    }
}
