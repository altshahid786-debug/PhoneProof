package com.phoneproof.core.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import com.phoneproof.core.model.TestCategory;
import com.phoneproof.core.model.TestMethod;

/**
 * Seeded diagnostic test catalog item.
 */
@Entity(tableName = "diagnostic_tests")
public class DiagnosticTestEntity {
    @PrimaryKey
    @NonNull
    public String id;

    @NonNull
    public TestCategory category;

    @NonNull
    public String name;

    @NonNull
    @ColumnInfo(name = "default_method")
    public TestMethod defaultMethod;

    @ColumnInfo(name = "requires_adb_phase3")
    public boolean requiresAdbPhase3;

    @NonNull
    public String guidance;

    @NonNull
    @ColumnInfo(name = "limitation_note")
    public String limitationNote;

    public DiagnosticTestEntity(
            @NonNull String id,
            @NonNull TestCategory category,
            @NonNull String name,
            @NonNull TestMethod defaultMethod,
            boolean requiresAdbPhase3,
            @NonNull String guidance,
            @NonNull String limitationNote
    ) {
        this.id = id;
        this.category = category;
        this.name = name;
        this.defaultMethod = defaultMethod;
        this.requiresAdbPhase3 = requiresAdbPhase3;
        this.guidance = guidance;
        this.limitationNote = limitationNote;
    }
}
