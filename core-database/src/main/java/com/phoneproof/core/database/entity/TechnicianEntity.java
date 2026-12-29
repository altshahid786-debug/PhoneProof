package com.phoneproof.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Technician profile stored locally for assigning inspections and reports.
 */
@Entity(tableName = "technicians")
public class TechnicianEntity {
    @PrimaryKey
    @NonNull
    public String id;

    @NonNull
    public String name;

    public String role;

    public boolean active;

    @ColumnInfo(name = "created_at_ms")
    public long createdAtMs;

    public TechnicianEntity(
            @NonNull String id,
            @NonNull String name,
            String role,
            boolean active,
            long createdAtMs
    ) {
        this.id = id;
        this.name = name;
        this.role = role;
        this.active = active;
        this.createdAtMs = createdAtMs;
    }
}
