package com.phoneproof.core.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.phoneproof.core.database.entity.AuditEventEntity;

import java.util.List;

@Dao
public interface AuditEventDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insert(AuditEventEntity event);

    @Query("SELECT * FROM audit_events ORDER BY timestamp_ms DESC LIMIT :limit")
    LiveData<List<AuditEventEntity>> observeRecent(int limit);

    @Query("SELECT * FROM audit_events WHERE inspection_id = :inspectionId ORDER BY timestamp_ms DESC")
    LiveData<List<AuditEventEntity>> observeForInspection(String inspectionId);

    @Query("SELECT * FROM audit_events WHERE inspection_id = :inspectionId ORDER BY timestamp_ms ASC")
    List<AuditEventEntity> getForInspectionSync(String inspectionId);
}
