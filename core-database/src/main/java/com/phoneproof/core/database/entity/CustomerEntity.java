package com.phoneproof.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Optional customer record associated with an inspection.
 * Only minimal contact data should be stored and only with explicit consent.
 */
@Entity(tableName = "customers")
public class CustomerEntity {
    @PrimaryKey
    @NonNull
    public String id;

    @NonNull
    @ColumnInfo(name = "display_name")
    public String displayName;

    public String phone;
    public String email;

    @ColumnInfo(name = "consent_recorded")
    public boolean consentRecorded;

    @ColumnInfo(name = "created_at_ms")
    public long createdAtMs;

    public CustomerEntity(
            @NonNull String id,
            @NonNull String displayName,
            String phone,
            String email,
            boolean consentRecorded,
            long createdAtMs
    ) {
        this.id = id;
        this.displayName = displayName;
        this.phone = phone;
        this.email = email;
        this.consentRecorded = consentRecorded;
        this.createdAtMs = createdAtMs;
    }
}
